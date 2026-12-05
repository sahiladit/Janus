"""Safe simulator: never opens programs or executes arbitrary commands."""
import asyncio
import json
import os

import httpx
from websockets.asyncio.client import connect


def execute(message):
    if message.get('action') == 'open_application' and message.get('parameters') == {'application': 'notepad'}:
        return 'completed', 'SIMULATED: Notepad opened (no real application launched).'
    return 'failed', 'Action not allowed by simulator'


async def main():
    base = os.environ.get('ONE_BASE_URL', 'http://127.0.0.1:8000').rstrip('/')
    with httpx.Client(base_url=base, headers={'Authorization': 'Bearer ' + os.environ['ONE_API_KEY']}) as client:
        response = client.post('/devices/register', json={'name': 'Windows Simulator on Mac'})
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
            status, result = execute(message)
            print(result, flush=True)
            await socket.send(json.dumps({'type': 'task_result', 'task_id': message['task_id'],
                                          'status': status, 'result': result}))


if __name__ == '__main__':
    asyncio.run(main())
