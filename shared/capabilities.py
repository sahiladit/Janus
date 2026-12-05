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
