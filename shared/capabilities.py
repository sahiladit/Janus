"""Version 1 wire contract, shared by Python backend and agents."""
from dataclasses import dataclass
from typing import Literal
from pydantic import BaseModel, ConfigDict


class StrictParameters(BaseModel):
    model_config = ConfigDict(extra='forbid', strict=True)


class NotepadParameters(StrictParameters):
    application: Literal['notepad']


class TextEditParameters(StrictParameters):
    application: Literal['textedit']


class StatusParameters(StrictParameters):
    pass


@dataclass(frozen=True)
class Capability:
    action: str
    label: str
    description: str
    parameters: type[BaseModel]
    default_allowed: bool
    simulated: bool

    def descriptor(self):
        return {'action': self.action, 'label': self.label,
                'description': self.description,
                'parameters_schema': self.parameters.model_json_schema(),
                'default_allowed': self.default_allowed,
                'simulated': self.simulated, 'version': 1}


REGISTRY = {
    'windows-simulator': {
        'open_application': Capability('open_application', 'Open Notepad',
            'Simulate opening Notepad; no real application launches.', NotepadParameters, True, True),
        'get_device_status': Capability('get_device_status', 'Device status',
            'Report the simulator status.', StatusParameters, False, True),
    },
    'macos-test': {
        'open_application': Capability('open_application', 'Open TextEdit',
            'Request TextEdit launch on macOS.', TextEditParameters, True, False),
        'get_device_status': Capability('get_device_status', 'Device status',
            'Report the local macOS test agent status.', StatusParameters, False, False),
    },
}


def get_capability(platform, action):
    return REGISTRY.get(platform, {}).get(action)

# Sprint 6A: new actions are separate permission scopes; no existing grant is widened.
REGISTRY['macos-test'].update({
    'open_calculator': Capability('open_calculator', 'Open Calculator', 'Launch macOS Calculator.', StatusParameters, False, False),
    'open_calendar': Capability('open_calendar', 'Open Calendar', 'Launch macOS Calendar.', StatusParameters, False, False),
    'get_storage_status': Capability('get_storage_status', 'Check storage', 'Report free and total storage on the home volume.', StatusParameters, False, False),
    'get_system_info': Capability('get_system_info', 'System information', 'Report macOS version and processor architecture.', StatusParameters, False, False),
})

# Sprint 6B: explicit typed arguments, independently checked on cloud and agent.
from datetime import date
from pydantic import Field, field_validator

class DocumentParameters(StrictParameters):
    text: str = Field(min_length=1, max_length=5000, pattern=r'^[^\x00]+$')

class CalendarParameters(StrictParameters):
    title: str = Field(min_length=1, max_length=120, pattern=r'^[^\x00]+$')
    date: str = Field(pattern=r'^\d{4}-\d{2}-\d{2}$')

    @field_validator('date')
    @classmethod
    def valid_date(cls, value):
        d = date.fromisoformat(value)
        if not 2000 <= d.year <= 2100:
            raise ValueError('Date outside supported range')
        return value

class FolderParameters(StrictParameters):
    path: str = Field(min_length=1, max_length=200, pattern=r'^[A-Za-z0-9_ .\-/]+$')

    @field_validator('path')
    @classmethod
    def safe_path(cls, value):
        if value == '.':
            return value
        if any(not p or p.startswith('.') or p != p.strip() for p in value.split('/')):
            raise ValueError('Only non-hidden relative paths are supported')
        return value

class FileParameters(FolderParameters):
    text: str = Field(min_length=1, max_length=5000, pattern=r'^[^\x00]+$')

class RunParameters(FolderParameters):
    pass

ADVANCED_ACTIONS = {
    'write_document': Capability('write_document', 'Write in TextEdit', 'Create a new unsaved TextEdit document with the supplied text.', DocumentParameters, False, False),
    'create_calendar_event': Capability('create_calendar_event', 'Create calendar event', 'Create one all-day event in the locally configured calendar. Ask for a year if unclear; no recurrence.', CalendarParameters, False, False),
    'open_vscode': Capability('open_vscode', 'Open VS Code', 'Open Visual Studio Code.', StatusParameters, False, False),
    'open_project': Capability('open_project', 'Open project folder', 'Open an existing relative folder in VS Code; dot means the approved workspace root.', FolderParameters, False, False),
    'create_project_folder': Capability('create_project_folder', 'Create project folder', 'Create a new relative folder inside the approved workspace. Parent folder must exist.', FolderParameters, False, False),
    'write_project_file': Capability('write_project_file', 'Create project file', 'Create a new file with supplied code or text in the approved workspace; never overwrite. Parent folder must exist.', FileParameters, False, False),
    'run_python_project': Capability('run_python_project', 'Run approved Python file', 'Run a locally reviewed and hash-approved Python entrypoint in the workspace. No shell commands.', RunParameters, False, False),
}
REGISTRY['macos-test'].update(ADVANCED_ACTIONS)
PARAMETERIZED_ACTIONS = {k for k, cap in ADVANCED_ACTIONS.items() if cap.parameters is not StatusParameters}
