from unittest.mock import patch
from fastapi.testclient import TestClient
from backend.app.main import create_app
from mac_agent import execute

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def test_mac_roundtrip(tmp_path):
    with TestClient(create_app(f'sqlite:///{tmp_path / "mac.db"}', KEY)) as client:
        reg = client.post('/devices/register', headers=HEADERS,
                          json={'name': 'Mac', 'platform': 'macos-test'}).json()
        did = reg['device_id']
        body = {'device_id': did, 'action': 'open_application', 'parameters': {'application': 'textedit'}}
        with client.websocket_connect(f'/ws/device/{did}', headers={'Authorization': 'Bearer ' + reg['device_token']}) as ws:
            assert ws.receive_json()['type'] == 'connected'
            assert client.post('/tasks', headers=HEADERS, json={**body, 'parameters': {'application': 'notepad'}}).status_code == 422
            task = client.post('/tasks', headers=HEADERS, json=body).json()
            with patch('mac_agent.sys.platform', 'darwin'), patch('mac_agent.subprocess.run') as run:
                status, result = execute(ws.receive_json())
                assert status == 'completed'
                assert run.call_args.args[0] == ['/usr/bin/open', '-a', 'TextEdit']
            ws.send_json({'type': 'task_result', 'task_id': task['task_id'], 'status': status, 'result': result})
            ws.send_json({'type': 'invalid'})
            assert ws.receive_json()['type'] == 'error'
            assert client.get('/tasks/' + task['task_id'], headers=HEADERS).json()['status'] == 'completed'


def test_mac_rejects_other_actions():
    with patch('mac_agent.subprocess.run') as run:
        assert execute({'action': 'run_shell', 'parameters': {'command': 'anything'}})[0] == 'failed'
        run.assert_not_called()
