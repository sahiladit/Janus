"""Temporary macOS test executor; only TextEdit is allowed."""
import asyncio
import subprocess
import sys

from windows_agent.simulator import main
from shared.capabilities import get_capability
from pydantic import ValidationError


def execute(message):
    action = message.get('action')
    cap = get_capability('macos-test', action)
    if cap is None:
        return 'failed', 'Action not allowed by macOS test agent'
    try:
        cap.parameters.model_validate(message.get('parameters'))
    except ValidationError:
        return 'failed', 'Invalid macOS parameters'
    if sys.platform != 'darwin':
        return 'failed', 'This agent requires macOS'
    if action == 'get_device_status':
        return 'completed', 'macOS test agent online.'
    if action != 'open_application':
        return 'failed', 'No executor for capability'
    try:
        subprocess.run(['/usr/bin/open', '-a', 'TextEdit'], check=True,
                       capture_output=True, text=True, timeout=15)
    except (OSError, subprocess.SubprocessError) as exc:
        return 'failed', f'TextEdit launch failed: {str(exc)[:500]}'
    return 'completed', 'macOS accepted the TextEdit launch request.'


if __name__ == '__main__':
    asyncio.run(main(executor=execute, name='Mac Test Agent', platform='macos-test'))
