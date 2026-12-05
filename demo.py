"""Command-line client standing in for the future Android app."""
import argparse
import os
import time
import httpx


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('application', nargs='?', choices=['notepad', 'textedit'], default='notepad')
    application = parser.parse_args().application
    platform = {'notepad': 'windows-simulator', 'textedit': 'macos-test'}[application]
    with httpx.Client(base_url=os.environ.get('ONE_BASE_URL', 'http://127.0.0.1:8000'),
                      headers={'Authorization': 'Bearer ' + os.environ['ONE_API_KEY']}) as client:
        r = client.get('/devices'); r.raise_for_status()
        devices = [d for d in r.json() if d['online'] and d['platform'] == platform]
        if len(devices) != 1:
            raise SystemExit(f'Start exactly one {platform} agent before running the demo.')
        r = client.post('/tasks', json={'device_id': devices[0]['device_id'],
            'action': 'open_application', 'parameters': {'application': application}})
        r.raise_for_status()
        task_id = r.json()['task_id']
        print(f'Task submitted: {task_id}', flush=True)
        for _ in range(30):
            r = client.get(f'/tasks/{task_id}'); r.raise_for_status()
            task = r.json()
            if task['status'] in ('completed', 'failed'):
                print(f"Status: {task['status']}\nResult: {task['result']}")
                return 0 if task['status'] == 'completed' else 1
            time.sleep(0.5)
        raise SystemExit('Timed out waiting for result')


if __name__ == '__main__':
    raise SystemExit(main())
