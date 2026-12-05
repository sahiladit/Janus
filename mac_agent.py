"""Temporary macOS test executor; allowlisted actions only."""
import asyncio
import subprocess
import sys
import shutil
import platform
from pathlib import Path

from windows_agent.simulator import main
from shared.capabilities import get_capability
from pydantic import ValidationError
from shared.capabilities import ADVANCED_ACTIONS
from mac_tools.advanced import execute as execute_advanced


def execute(message):
    action = message.get('action')
    cap = get_capability('macos-test', action)
    if cap is None:
        return 'failed', 'Action not allowed by macOS test agent'
    try:
        parameters = cap.parameters.model_validate(message.get('parameters')).model_dump()
    except ValidationError:
        return 'failed', 'Invalid macOS parameters'
    if sys.platform != 'darwin':
        return 'failed', 'This agent requires macOS'
    if action in ADVANCED_ACTIONS:
        return execute_advanced(action, parameters)
    if action == 'get_device_status':
        return 'completed', 'macOS test agent online.'
    if action == 'get_storage_status':
        try:
            usage = shutil.disk_usage(Path.home())
            return 'completed', f'{usage.free / 1024**3:.1f} GiB free of {usage.total / 1024**3:.1f} GiB on the home volume.'
        except OSError:
            return 'failed', 'Could not read storage information.'
    if action == 'get_system_info':
        return 'completed', f'macOS {platform.mac_ver()[0]} · {platform.machine()}'
    app = {'open_application': 'TextEdit', 'open_calculator': 'Calculator', 'open_calendar': 'Calendar'}.get(action)
    if app is None:
        return 'failed', 'No executor for capability'
    try:
        subprocess.run(['/usr/bin/open', '-a', app], check=True,
                       capture_output=True, text=True, timeout=15)
    except (OSError, subprocess.SubprocessError) as exc:
        return 'failed', f'{app} launch failed.'
    return 'completed', f'macOS accepted the {app} launch request.'


if __name__ == '__main__':
    asyncio.run(main(executor=execute, name='Mac Test Agent', platform='macos-test'))
