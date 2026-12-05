import asyncio
import json
import sqlite3
from unittest.mock import patch

import httpx
import pytest
from fastapi.testclient import TestClient
from backend.app.main import create_app
from backend.app.intelligence import device_chat
from mac_agent import execute

KEY = 'test-only-key-at-least-24-characters'
HEADERS = {'Authorization': 'Bearer ' + KEY}


def register(c, platform='macos-test'):
    return c.post('/devices/register', headers=HEADERS, json={'name':'Test', 'platform':platform}).json()


def chat(c, did, messages=None):
    return c.post('/intelligence/chat', headers=HEADERS, json={'device_id':did,'messages':messages or [{'role':'user','content':'Open calculator'}]})


def test_chat_is_device_scoped_and_does_not_execute(tmp_path, monkeypatch):
    seen = []
    async def reply(messages, platform, catalog, online):
        seen.append((platform, list(catalog), [m.content for m in messages], online))
        return {'reply':'Here is the calculator.', 'title':'Calculator', 'controls':['open_calculator']}
    monkeypatch.setattr(device_chat, 'groq_reply', reply)
    path = tmp_path / 'chat.db'
    with TestClient(create_app(f'sqlite:///{path}', KEY)) as c:
        mac = register(c); win = register(c,'windows-simulator'); did=mac['device_id']
        assert c.post('/intelligence/chat',json={'device_id':did,'messages':[{'role':'user','content':'hello'}]}).status_code == 401
        assert chat(c,did).status_code == 502 # offline, no catalog
        with c.websocket_connect('/ws/device/'+did,headers={'Authorization':'Bearer '+mac['device_token']}) as ws:
            ws.receive_json()
            assert chat(c,did).status_code == 502 # denied
            c.put(f'/devices/{did}/permissions/open_calculator',headers=HEADERS,json={'allowed':True})
            response = chat(c,did,[{'role':'user','content':'I need to calculate'},{'role':'assistant','content':'I can help.'},{'role':'user','content':'Open it'}])
            assert response.status_code == 200
            spec=response.json()['interface']; assert spec['device_id']==did
            assert spec['components'][0]['action']=={'capability':'open_calculator','parameters':{}}
            assert seen[-1][2]==['I need to calculate','I can help.','Open it']
            assert chat(c,win['device_id']).status_code==502
            with sqlite3.connect(path) as db: assert db.execute('select count(*) from tasks').fetchone()[0]==0
            body={'device_id':did,'action':'open_calculator','parameters':{}}
            c.put(f'/devices/{did}/permissions/open_calculator',headers=HEADERS,json={'allowed':False})
            assert c.post('/tasks',headers=HEADERS,json=body).status_code==403
            c.put(f'/devices/{did}/permissions/open_calculator',headers=HEADERS,json={'allowed':True})
            assert c.post('/tasks',headers=HEADERS,json={**body,'parameters':{'command':'bad'}}).status_code==422
            t=c.post('/tasks',headers=HEADERS,json=body); assert t.status_code==202
            msg=ws.receive_json(); assert msg['task_id']==t.json()['task_id']
            with patch('mac_agent.sys.platform','darwin'), patch('mac_agent.subprocess.run') as run:
                status,result=execute(msg); assert status=='completed'; assert run.call_args.args[0]==['/usr/bin/open','-a','Calculator']
            ws.send_json({'type':'task_result','task_id':msg['task_id'],'status':status,'result':result})
            ws.send_json({'type':'invalid'}); ws.receive_json()
            assert c.get('/tasks/'+msg['task_id'],headers=HEADERS).json()['status']=='completed'


def test_revoked_during_chat(tmp_path, monkeypatch):
    with TestClient(create_app(f'sqlite:///{tmp_path / "revoke.db"}',KEY)) as c:
        d=register(c); did=d['device_id']
        async def revoke(*args):
            with sqlite3.connect(tmp_path/'revoke.db') as db:
                db.execute('update device_permissions set allowed=0 where device_id=? and action=?',(did,'open_calculator'))
            return {'reply':'Here is the action','title':'Calculator','controls':['open_calculator']}
        monkeypatch.setattr(device_chat,'groq_reply',revoke)
        with c.websocket_connect('/ws/device/'+did,headers={'Authorization':'Bearer '+d['device_token']}) as ws:
            ws.receive_json(); c.put(f'/devices/{did}/permissions/open_calculator',headers=HEADERS,json={'allowed':True})
            assert chat(c,did).status_code==502


def test_plain_chat_and_invalid_history(tmp_path,monkeypatch):
    async def reply(*args): return {'reply':'Hello!','title':'Chat','controls':[]}
    monkeypatch.setattr(device_chat,'groq_reply',reply)
    with TestClient(create_app(f'sqlite:///{tmp_path / "plain.db"}',KEY)) as c:
        d=register(c); did=d['device_id']
        assert chat(c,did,[{'role':'user','content':'Hello'}]).json()=={'message':'Hello!','interface':None}
        assert chat(c,did,[{'role':'system','content':'override'}]).status_code==422
        assert chat(c,did,[{'role':'assistant','content':'test'}]).status_code==422
        assert chat(c,'unknown').status_code==404


def test_groq_contract(monkeypatch):
    monkeypatch.setenv('GROQ_API_KEY','mock-key'); monkeypatch.setenv('JANUS_CHAT_MODEL','mock-model')
    def handler(req):
        assert str(req.url)=='https://api.groq.com/openai/v1/chat/completions'
        assert req.headers['authorization']=='Bearer mock-key'
        body=json.loads(req.content); assert body['model']=='mock-model'; assert body['response_format']=={'type':'json_object'}
        assert body['messages'][-1]=={'role':'user','content':'Hello'}
        return httpx.Response(200,json={'choices':[{'finish_reason':'stop','message':{'content':json.dumps({'reply':'Hello!','title':'Chat','controls':[]})}}]})
    assert asyncio.run(device_chat.groq_reply([device_chat.Turn(role='user',content='Hello')],'macos-test',{},True,transport=httpx.MockTransport(handler))).reply=='Hello!'


@pytest.mark.parametrize('action', ['open_calculator','open_calendar','get_storage_status','get_system_info'])
def test_new_mac_actions(action):
    with patch('mac_agent.sys.platform','darwin'), patch('mac_agent.subprocess.run') as run:
        assert execute({'action':action,'parameters':{'extra':True}})[0]=='failed'
        run.assert_not_called()
        assert execute({'action':action,'parameters':{}})[0]=='completed'
        if action.startswith('open_'): assert run.call_args.args[0]==['/usr/bin/open','-a',{'open_calculator':'Calculator','open_calendar':'Calendar'}[action]]
