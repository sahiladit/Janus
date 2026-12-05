from fastapi.testclient import TestClient
from backend.app.main import create_app
from windows_agent.simulator import execute

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def register(client):
    return client.post('/devices/register', headers=HEADERS, json={'name': 'Test'}).json()


def test_discovery_and_policy_roundtrip(tmp_path):
    url = f'sqlite:///{tmp_path / "cap.db"}'
    with TestClient(create_app(url, KEY)) as client:
        reg = register(client)
        did = reg['device_id']
        root = f'/devices/{did}'
        status = {'device_id': did, 'action': 'get_device_status', 'parameters': {}}
        assert client.get(root + '/capabilities').status_code == 401
        caps = client.get(root + '/capabilities', headers=HEADERS).json()['capabilities']
        assert {c['action']: c['allowed'] for c in caps} == {'open_application': True, 'get_device_status': False}
        assert all(c['parameters_schema']['additionalProperties'] is False for c in caps)
        path = root + '/permissions/get_device_status'
        assert client.put(path, json={'allowed': True}).status_code == 401
        assert client.put(path, headers=HEADERS, json={'allowed': 'true'}).status_code == 422
        assert client.put(root + '/permissions/run_shell', headers=HEADERS, json={'allowed': True}).status_code == 404
        with client.websocket_connect(f'/ws/device/{did}', headers={'Authorization': 'Bearer ' + reg['device_token']}) as ws:
            assert ws.receive_json()['type'] == 'connected'
            assert client.post('/tasks', headers=HEADERS, json=status).status_code == 403
            assert client.put(path, headers=HEADERS, json={'allowed': True}).status_code == 200
            assert client.post('/tasks', headers=HEADERS, json={**status, 'parameters': {'extra': 1}}).status_code == 422
            assert client.post('/tasks', headers=HEADERS, json={**status, 'action': 'run_shell'}).status_code == 422
            task = client.post('/tasks', headers=HEADERS, json=status)
            assert task.status_code == 202
            msg = ws.receive_json()
            assert msg['parameters'] == {}
            state, result = execute(msg)
            ws.send_json({'type': 'task_result', 'task_id': msg['task_id'], 'status': state, 'result': result})
            ws.send_json({'type': 'invalid'})
            assert ws.receive_json()['type'] == 'error'
            assert client.get('/tasks/' + msg['task_id'], headers=HEADERS).json()['status'] == 'completed'
            assert client.put(path, headers=HEADERS, json={'allowed': False}).status_code == 200
            assert client.post('/tasks', headers=HEADERS, json=status).status_code == 403
            launch = {**status, 'action': 'open_application', 'parameters': {'application': 'notepad'}}
            assert client.put(root + '/permissions/open_application', headers=HEADERS, json={'allowed': False}).status_code == 200
            assert client.post('/tasks', headers=HEADERS, json=launch).status_code == 403
    with TestClient(create_app(url, KEY)) as client:
        caps = client.get(root + '/capabilities', headers=HEADERS).json()['capabilities']
        assert not any(c['allowed'] for c in caps)


def test_agents_reject_extra_parameters():
    assert execute({'action': 'open_application', 'parameters': {'application': 'notepad', 'command': 'extra'}})[0] == 'failed'
    assert execute({'action': 'get_device_status', 'parameters': {'unexpected': True}})[0] == 'failed'
    assert execute({'action': 'get_device_status', 'parameters': {}})[0] == 'completed'


def test_upgrade_preserves_existing_tables(tmp_path):
    from sqlalchemy import create_engine, text
    url = f'sqlite:///{tmp_path / "old.db"}'
    engine = create_engine(url)
    with engine.begin() as db:
        db.execute(text('CREATE TABLE devices (id VARCHAR PRIMARY KEY, name VARCHAR NOT NULL, platform VARCHAR NOT NULL, token_hash VARCHAR NOT NULL, last_seen VARCHAR)'))
        db.execute(text('CREATE TABLE tasks (id VARCHAR PRIMARY KEY, device_id VARCHAR NOT NULL, action VARCHAR NOT NULL, application VARCHAR NOT NULL, status VARCHAR NOT NULL, result VARCHAR, created_at VARCHAR NOT NULL)'))
        db.execute(text("INSERT INTO devices VALUES ('old-device', 'Old', 'windows-simulator', 'hash', NULL)"))
        db.execute(text("INSERT INTO tasks VALUES ('old-task', 'old-device', 'open_application', 'notepad', 'completed', 'old result', '2026-01-01')"))
    engine.dispose()
    with TestClient(create_app(url, KEY)) as client:
        assert client.get('/tasks/old-task', headers=HEADERS).json()['result'] == 'old result'
        assert client.get('/devices/old-device/capabilities', headers=HEADERS).status_code == 200
