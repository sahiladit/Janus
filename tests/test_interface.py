from fastapi.testclient import TestClient
from backend.app.main import create_app

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}

def test_interface_templates(tmp_path):
    with TestClient(create_app(f'sqlite:///{tmp_path / "ui.db"}', KEY)) as c:
        for platform, app in [('macos-test', 'textedit'), ('windows-simulator', 'notepad')]:
            reg = c.post('/devices/register', headers=HEADERS, json={'name': 'Test', 'platform': platform}).json()
            root = '/devices/' + reg['device_id']
            path = root + '/interface'
            assert c.get(path).status_code == 401
            assert c.get(path + '?mode=bad', headers=HEADERS).status_code == 422
            for mode, expected in [('overview', ['open_application', 'get_device_status']), ('launch', ['open_application']), ('status', ['get_device_status'])]:
                spec = c.get(path, params={'mode': mode}, headers=HEADERS).json()
                assert spec['version'] == 1 and spec['device_id'] == reg['device_id']
                actions = [n['action'] for n in spec['components'] if n['type'] == 'button']
                assert [a['capability'] for a in actions] == expected
                assert len({n['id'] for n in spec['components']}) == len(spec['components'])
                for a in actions:
                    assert a['parameters'] == ({'application': app} if a['capability'] == 'open_application' else {})
            with c.websocket_connect('/ws/device/' + reg['device_id'], headers={'Authorization': 'Bearer ' + reg['device_token']}) as ws:
                assert ws.receive_json()['type'] == 'connected'
                # Spec creation is not a grant.
                assert c.post('/tasks', headers=HEADERS, json={'device_id': reg['device_id'], 'action': 'get_device_status', 'parameters': {}}).status_code == 403
        assert c.get('/devices/missing/interface', headers=HEADERS).status_code == 404
