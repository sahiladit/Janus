from fastapi.testclient import TestClient
from backend.app.main import create_app
from windows_agent.simulator import execute

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def test_task_roundtrip(tmp_path):
    app = create_app(f'sqlite:///{tmp_path / "test.db"}', KEY)
    with TestClient(app) as client:
        assert client.get('/health').json()['database'] == 'connected'
        assert client.get('/devices').status_code == 401
        reg = client.post('/devices/register', headers=HEADERS, json={'name': 'Test'}).json()
        did = reg['device_id']
        body = {'device_id': did, 'action': 'open_application', 'parameters': {'application': 'notepad'}}
        assert client.post('/tasks', headers=HEADERS, json=body).status_code == 409
        with client.websocket_connect(f'/ws/device/{did}', headers={'Authorization': 'Bearer ' + reg['device_token']}) as ws:
            assert ws.receive_json()['type'] == 'connected'
            assert client.get('/devices', headers=HEADERS).json()[0]['online']
            bad = {**body, 'parameters': {'application': 'powershell'}}
            assert client.post('/tasks', headers=HEADERS, json=bad).status_code == 422
            response = client.post('/tasks', headers=HEADERS, json=body)
            assert response.status_code == 202
            task = ws.receive_json()
            status, result = execute(task)
            ws.send_json({'type': 'task_result', 'task_id': task['task_id'], 'status': status, 'result': result})
            ws.send_json({'type': 'invalid'})
            assert ws.receive_json()['type'] == 'error'  # barrier after result commit
            stored = client.get('/tasks/' + task['task_id'], headers=HEADERS).json()
            assert stored['status'] == 'completed'
            assert stored['result'].startswith('SIMULATED:')
        assert not client.get('/devices', headers=HEADERS).json()[0]['online']


def test_simulator_rejects_unknown_actions():
    assert execute({'action': 'run_shell', 'parameters': {'command': 'anything'}})[0] == 'failed'
