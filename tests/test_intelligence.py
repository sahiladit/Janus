import asyncio
import json
import httpx
import pytest
from fastapi.testclient import TestClient
from backend.app.main import create_app
from backend.app.intelligence.planner import cloud_plan, Plan, PlannerError

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def test_ai_workspace_requires_tap_and_rechecks_permissions(tmp_path):
    calls = []
    async def planner(prompt, platform, catalog):
        calls.append((prompt, platform, list(catalog)))
        return Plan(kind='workspace', title='Writing desk', controls=['connection', 'launch_textedit', 'activity'])
    with TestClient(create_app(f'sqlite:///{tmp_path / "ai.db"}', KEY, planner=planner)) as c:
        device = c.post('/devices/register', headers=HEADERS, json={'name':'Private name', 'platform':'macos-test'}).json()
        id = device['device_id']; body = {'device_id':id, 'prompt':'I want a quiet place to write'}
        assert c.post('/intelligence/plan', json=body).status_code == 401
        assert c.post('/intelligence/plan', headers=HEADERS, json=body).status_code == 409
        with c.websocket_connect('/ws/device/'+id, headers={'Authorization':'Bearer '+device['device_token']}) as ws:
            assert ws.receive_json()['type'] == 'connected'
            r = c.post('/intelligence/plan', headers=HEADERS, json=body)
            assert r.status_code == 200
            assert calls == [(body['prompt'], 'macos-test', ['connection','activity','launch_textedit'])]
            spec = r.json()['interface']; assert spec['device_id'] == id
            action = spec['components'][1]['action']; assert action['parameters'] == {'application':'textedit'}
            # Plan does not create or dispatch a task; inspect SQLite and the first delivered task ID.
            import sqlite3
            with sqlite3.connect(tmp_path/'ai.db') as db:
                assert db.execute('select count(*) from tasks').fetchone()[0] == 0
            c.put(f'/devices/{id}/permissions/open_application', headers=HEADERS,json={'allowed':False})
            assert c.post('/intelligence/plan',headers=HEADERS,json=body).status_code == 502
            task = {'device_id':id,'action':action['capability'],'parameters':action['parameters']}
            assert c.post('/tasks',headers=HEADERS,json=task).status_code == 403
            c.put(f'/devices/{id}/permissions/open_application',headers=HEADERS,json={'allowed':True})
            submitted = c.post('/tasks',headers=HEADERS,json=task)
            assert submitted.status_code == 202
            assert ws.receive_json()['task_id'] == submitted.json()['task_id']
            ws.send_json({'type':'task_result','task_id':submitted.json()['task_id'],'status':'completed','result':'mocked launch'})


@pytest.mark.parametrize('result,status', [
    ({'kind':'workspace','title':'bad','controls':['run_shell']},502),
    ({'kind':'workspace','title':'bad','controls':['launch_textedit','launch_textedit']},502),
    ({'kind':'workspace','title':'bad','controls':['launch_notepad']},502),
    ({'kind':'workspace','title':'bad','controls':['inspect']},502),
    ({'kind':'workspace','title':'bad','controls':[], 'device_id':'another'},502),
    ({'kind':'unsupported','title':'Unavailable','controls':[]},200),
])
def test_untrusted_plan(tmp_path,result,status):
    async def planner(*args): return result
    with TestClient(create_app(f'sqlite:///{tmp_path / "bad.db"}',KEY,planner=planner)) as c:
        d = c.post('/devices/register',headers=HEADERS,json={'name':'Test','platform':'macos-test'}).json()
        with c.websocket_connect('/ws/device/'+d['device_id'],headers={'Authorization':'Bearer '+d['device_token']}) as ws:
            ws.receive_json()
            r = c.post('/intelligence/plan',headers=HEADERS,json={'device_id':d['device_id'],'prompt':'test'})
            assert r.status_code == status
            if status == 200: assert r.json()['interface'] is None


def test_provider_contract(monkeypatch):
    monkeypatch.setenv('JANUS_AI_PROVIDER','openai')
    monkeypatch.setenv('OPENAI_API_KEY','mock-provider-key')
    def handler(req):
        assert str(req.url) == 'https://api.openai.com/v1/responses'
        assert req.headers['authorization'] == 'Bearer mock-provider-key'
        body = json.loads(req.content)
        assert body['store'] is False and body['text']['format']['strict'] is True
        assert json.loads(body['input']) == {'request':'test','platform':'macos-test','controls':{'connection':{'type':'status','label':'Connection'}}}
        assert body['text']['format']['schema']['properties']['controls']['items']['enum'] == ['connection']
        return httpx.Response(200,json={'status':'completed','output':[{'type':'message','content':[{'type':'output_text','text':json.dumps({'kind':'workspace','title':'Overview','controls':['connection']})}]}]})
    result = asyncio.run(cloud_plan('test','macos-test',{'connection':{'type':'status','label':'Connection'}},transport=httpx.MockTransport(handler)))
    assert result.controls == ['connection']


def test_no_key(monkeypatch):
    monkeypatch.setenv('JANUS_AI_PROVIDER','openai')
    monkeypatch.delenv('OPENAI_API_KEY',raising=False)
    with pytest.raises(PlannerError,match='not configured'):
        asyncio.run(cloud_plan('test','macos-test',{}))


@pytest.mark.parametrize('response,expected', [(429,503),(401,503),(500,502)])
def test_provider_errors(monkeypatch,response,expected):
    monkeypatch.setenv('JANUS_AI_PROVIDER','openai')
    monkeypatch.setenv('OPENAI_API_KEY','mock-provider-key')
    with pytest.raises(PlannerError) as e:
        asyncio.run(cloud_plan('test','macos-test',{'connection':{}},transport=httpx.MockTransport(lambda req:httpx.Response(response,text='secret error body'))))
    assert e.value.status == expected and 'secret error body' not in str(e.value)
