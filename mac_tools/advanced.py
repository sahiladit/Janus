"""Mac actions use fixed OS scripts with data arguments; no generated AppleScript or shell."""
import hashlib
import os
from pathlib import Path
import subprocess
import sys
import tempfile
from datetime import date

TEXTEDIT = '''on run argv
    tell application "TextEdit"
        activate
        set doc to make new document
        set text of doc to item 1 of argv
        return "Document created"
    end tell
end run'''

CALENDAR = '''on run argv
    set eventTitle to item 1 of argv
    set calendarName to item 5 of argv
    set eventDate to current date
    set day of eventDate to 1
    set year of eventDate to (item 2 of argv as integer)
    set month of eventDate to (item 3 of argv as integer)
    set day of eventDate to (item 4 of argv as integer)
    set time of eventDate to 0
    set nextDate to eventDate + 36 * hours
    set time of nextDate to 0
    tell application "Calendar"
        set matchingCalendars to calendars whose name is calendarName
        if (count matchingCalendars) is not 1 then error "Configure a unique writable Janus calendar"
        set targetCalendar to item 1 of matchingCalendars
        tell targetCalendar
            set newEvent to make new event with properties {summary:eventTitle, start date:eventDate, end date:nextDate, allday event:true}
            return uid of newEvent
        end tell
    end tell
end run'''


def workspace_path(relative):
    raw = os.getenv('JANUS_WORKSPACE_ROOT', '').strip()
    if not raw:
        raise ValueError('Set JANUS_WORKSPACE_ROOT locally before using project actions.')
    root = Path(raw).expanduser().resolve(strict=True)
    if not root.is_dir() or root == Path.home().resolve() or root == Path('/'):
        raise ValueError('Use a dedicated workspace directory, not your home or filesystem root.')
    path = root
    if relative != '.':
        for part in relative.split('/'):
            if not part or part.startswith('.') or part != part.strip():
                raise ValueError('Use a non-hidden relative path.')
            path = path / part
            if path.is_symlink():
                raise ValueError('Symbolic links are not allowed.')
    if not path.resolve().is_relative_to(root):
        raise ValueError('Path is outside the approved workspace.')
    return root, path


def apple(script, *args):
    return subprocess.run(['/usr/bin/osascript', '-e', script, '--', *args],
                          check=True, capture_output=True, text=True, timeout=45).stdout.strip()


def run_reviewed(root, path):
    # Explicit local opt-in for a reviewed file; this is NOT a sandbox.
    approved = os.getenv('JANUS_RUN_FILE', '')
    checksum = os.getenv('JANUS_RUN_SHA256', '').lower()
    if (not approved or path.relative_to(root).as_posix() != approved or not path.is_file()
            or path.suffix != '.py' or len(checksum) != 64):
        raise ValueError('Approve a specific Python file and SHA-256 locally before running it.')
    if path.stat().st_size > 1_000_000 or hashlib.sha256(path.read_bytes()).hexdigest() != checksum:
        raise ValueError('File differs from the locally reviewed version. Review it again.')
    # No inherited Janus keys, shell, arbitrary arguments or user site packages.
    env = {'PATH': '/usr/bin:/bin', 'LANG': 'en_US.UTF-8', 'HOME': str(Path.home())}
    # Limit captured output without buffering unbounded data; kill after a short deadline.
    import signal
    import resource
    def limits():
        resource.setrlimit(resource.RLIMIT_FSIZE, (65536, 65536))
    with tempfile.TemporaryFile() as out:
        proc = subprocess.Popen([sys.executable, '-I', str(path)], cwd=root, env=env,
                                stdin=subprocess.DEVNULL, stdout=out, stderr=subprocess.STDOUT,
                                start_new_session=True, preexec_fn=limits)
        try:
            code = proc.wait(timeout=15)
        except subprocess.TimeoutExpired:
            os.killpg(proc.pid, signal.SIGKILL)
            proc.wait()
            return 'failed', 'Python run timed out after 15 seconds.'
        finally:
            # Stop any child processes still in the same process group.
            try: os.killpg(proc.pid, signal.SIGKILL)
            except ProcessLookupError: pass
        out.seek(0)
        text = out.read(800).decode('utf-8', errors='replace')
    return ('completed' if code == 0 else 'failed'), f'Python exit {code}\n{text}'[:1000]


def execute(action, p):
    try:
        if action == 'write_document':
            apple(TEXTEDIT, p['text'])
            return 'completed', 'Created a new TextEdit document. It is not saved yet.'
        if action == 'create_calendar_event':
            d = date.fromisoformat(p['date'])
            uid = apple(CALENDAR, p['title'], str(d.year), str(d.month), str(d.day), os.getenv('JANUS_CALENDAR_NAME', 'Janus'))
            if not uid:
                return 'failed', 'Calendar did not confirm the event; check Calendar before retrying.'
            return 'completed', f'Created all-day event: {p["title"]} on {p["date"]}.'
        if action == 'open_vscode':
            subprocess.run(['/usr/bin/open', '-a', 'Visual Studio Code'], check=True, capture_output=True, timeout=15)
            return 'completed', 'VS Code launch requested.'
        root, path = workspace_path(p['path'])
        if action == 'open_project':
            if not path.is_dir(): raise ValueError('Folder does not exist.')
            subprocess.run(['/usr/bin/open', '-a', 'Visual Studio Code', str(path)], check=True, capture_output=True, timeout=15)
            return 'completed', f'VS Code folder launch requested: {p["path"]}'
        if action == 'create_project_folder':
            path.mkdir(mode=0o700, parents=False, exist_ok=False)
            return 'completed', f'Created folder {p["path"]}.'
        if action == 'write_project_file':
            if path.suffix.lower() not in {'.py', '.kt', '.md', '.txt', '.json', '.xml'}:
                raise ValueError('Unsupported file type.')
            if not path.parent.is_dir(): raise ValueError('Create the parent folder locally first.')
            # Exclusive creation; never replace an existing file or follow a final symlink.
            fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL | os.O_NOFOLLOW, 0o600)
            with os.fdopen(fd, 'w', encoding='utf-8') as f: f.write(p['text'])
            return 'completed', f'Created {p["path"]}. Existing files were not modified.'
        if action == 'run_python_project':
            return run_reviewed(root, path)
    except FileExistsError:
        return 'failed', 'File already exists; Janus will not overwrite it.'
    except ValueError as exc:
        return 'failed', str(exc)[:300]
    except (OSError, subprocess.SubprocessError):
        return 'failed', 'Operation failed or timed out. Check macOS Automation permissions, app installation and workspace settings before retrying.'
    return 'failed', 'Unsupported advanced operation.'
