"""Command-line client standing in for the future Android app."""
import os
import time
import httpx


def main():
    with httpx.Client(base_url=os.environ.get('ONE_BASE_URL', 'http://127.0.0.1:8000'),
                      headers={'Authorization': 'Bearer ' + os.environ['ONE_API_KEY']}) as client:
        r = client.get('/devices'); r.raise_for_status()
        devices = [d for d in r.json() if d['online']]
        if len(devices) != 1:
            raise SystemExit('Start exactly one simulator before running the demo.')
        r = client.post('/tasks', json={'device_id': devices[0]['device_id'],
            'action': 'open_application', 'parameters': {'application': 'notepad'}})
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
