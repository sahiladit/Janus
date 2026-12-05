"""Safe simulator: never opens programs or executes arbitrary commands."""
import asyncio
import json
import os

from pydantic import ValidationError
from shared.capabilities import get_capability

import httpx
from websockets.asyncio.client import connect


def execute(message):
    action = message.get('action')
    cap = get_capability('windows-simulator', action)
    if cap is None:
        return 'failed', 'Action not allowed by simulator'
    try:
        cap.parameters.model_validate(message.get('parameters'))
    except ValidationError:
        return 'failed', 'Invalid simulator parameters'
    if action == 'open_application':
        return 'completed', 'SIMULATED: Notepad opened (no real application launched).'
    if action == 'get_device_status':
        return 'completed', 'SIMULATED: Windows simulator online; no actual Windows system inspected.'
    return 'failed', 'No executor for capability'


async def main(executor=execute, name='Windows Simulator on Mac', platform='windows-simulator'):
    base = os.environ.get('ONE_BASE_URL', 'http://127.0.0.1:8000').rstrip('/')
    with httpx.Client(base_url=base, headers={'Authorization': 'Bearer ' + os.environ['ONE_API_KEY']}) as client:
        response = client.post('/devices/register', json={'name': name, 'platform': platform})
        response.raise_for_status()
        registration = response.json()
    device_id = registration['device_id']
    print(f'Device ID: {device_id}', flush=True)
    ws_base = base.replace('https://', 'wss://', 1) if base.startswith('https://') else base.replace('http://', 'ws://', 1)
    async with connect(f'{ws_base}/ws/device/{device_id}', additional_headers={
        'Authorization': 'Bearer ' + registration['device_token']}) as socket:
        print(await socket.recv(), flush=True)
        while True:
            try:
                message = json.loads(await asyncio.wait_for(socket.recv(), timeout=15))
            except asyncio.TimeoutError:
                await socket.send(json.dumps({'type': 'heartbeat'}))
                continue
            if message.get('type') != 'task':
                continue
            status, result = executor(message)
            print(result, flush=True)
            await socket.send(json.dumps({'type': 'task_result', 'task_id': message['task_id'],
                                          'status': status, 'result': result}))


if __name__ == '__main__':
    asyncio.run(main())
