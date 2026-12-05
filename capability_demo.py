"""Sprint 2 CLI: discovery, explicit grant/revoke, and generic task submission."""
import argparse
import json
import os
import time
import httpx


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--platform', choices=['windows-simulator', 'macos-test'], default='windows-simulator')
    parser.add_argument('--device-id', help='Target a specific registered device instead of auto-selecting')
    sub = parser.add_subparsers(dest='command', required=True)
    sub.add_parser('list')
    for command in ('grant', 'revoke'):
        sub.add_parser(command).add_argument('action')
    run = sub.add_parser('run')
    run.add_argument('action')
    run.add_argument('parameters', nargs='?', default='{}')
    args = parser.parse_args()
    with httpx.Client(base_url=os.environ.get('ONE_BASE_URL', 'http://127.0.0.1:8000'),
                      headers={'Authorization': 'Bearer ' + os.environ['ONE_API_KEY']}) as client:
        if args.device_id:
            device = args.device_id
        else:
            r = client.get('/devices'); r.raise_for_status()
            devices = [d for d in r.json() if d['online'] and d['platform'] == args.platform]
            if len(devices) != 1:
                raise SystemExit('Connect exactly one matching agent or specify --device-id.')
            device = devices[0]['device_id']
        root = f'/devices/{device}'
        if args.command == 'list':
            response = client.get(root + '/capabilities')
        elif args.command in ('grant', 'revoke'):
            response = client.put(root + '/permissions/' + args.action,
                                  json={'allowed': args.command == 'grant'})
        else:
            try:
                params = json.loads(args.parameters)
            except ValueError:
                raise SystemExit('Parameters must be valid JSON.')
            response = client.post('/tasks', json={'device_id': device, 'action': args.action,
                                                  'parameters': params})
        if response.is_error:
            print(f'HTTP {response.status_code}: {response.text}')
            return 1
        print(json.dumps(response.json(), indent=2))
        if args.command != 'run':
            return 0
        task_id = response.json()['task_id']
        for _ in range(30):
            response = client.get('/tasks/' + task_id); response.raise_for_status()
            task = response.json()
            if task['status'] in ('completed', 'failed'):
                print(json.dumps(task, indent=2))
                return 0 if task['status'] == 'completed' else 1
            time.sleep(0.5)
        raise SystemExit('Timed out waiting for result.')


if __name__ == '__main__':
    raise SystemExit(main())
