import asyncio
import json

import httpx
import pytest

from backend.app.intelligence.planner import cloud_plan, render_plan, PlannerError

CATALOG = {'connection': {'type': 'status', 'label': 'Connection'}}


@pytest.fixture(autouse=True)
def groq_env(monkeypatch):
    monkeypatch.setenv('JANUS_AI_PROVIDER', 'groq')
    monkeypatch.setenv('GROQ_API_KEY', 'mock-groq-key')
    monkeypatch.delenv('JANUS_AI_MODEL', raising=False)
    monkeypatch.delenv('OPENAI_API_KEY', raising=False)


def call(handler):
    return asyncio.run(cloud_plan('test', 'macos-test', CATALOG,
                                  transport=httpx.MockTransport(handler)))


def reply(plan, finish='stop'):
    return httpx.Response(200, json={'choices': [{'finish_reason': finish,
        'message': {'content': json.dumps(plan)}}]})


def test_groq_contract():
    def handler(req):
        assert str(req.url) == 'https://api.groq.com/openai/v1/chat/completions'
        assert req.headers['authorization'] == 'Bearer mock-groq-key'
        body = json.loads(req.content)
        assert body['model'] == 'openai/gpt-oss-120b'
        assert body['response_format']['json_schema']['strict'] is True
        assert body['response_format']['json_schema']['schema']['properties']['controls']['items']['enum'] == ['connection']
        assert json.loads(body['messages'][1]['content']) == {'request': 'test', 'platform': 'macos-test', 'controls': CATALOG}
        return reply({'kind': 'workspace', 'title': 'Overview', 'controls': ['connection']})
    result = call(handler)
    assert result.controls == ['connection']
    assert render_plan(result, 'device', CATALOG)['kind'] == 'workspace'


def test_groq_missing_key(monkeypatch):
    monkeypatch.delenv('GROQ_API_KEY')
    with pytest.raises(PlannerError, match='GROQ_API_KEY') as exc:
        call(lambda req: pytest.fail('Unexpected network call'))
    assert exc.value.status == 503


@pytest.mark.parametrize('code,expected', [(401,503),(403,503),(429,503),(500,502)])
def test_groq_http_errors(code, expected):
    with pytest.raises(PlannerError) as exc:
        call(lambda req: httpx.Response(code, text='private error body'))
    assert exc.value.status == expected
    assert 'private error body' not in str(exc.value)


def test_groq_catalog_revalidation():
    result = call(lambda req: reply({'kind':'workspace','title':'bad','controls':['run_shell']}))
    with pytest.raises(PlannerError):
        render_plan(result, 'device', CATALOG)


@pytest.mark.parametrize('data', [{'choices': []}, {'choices': [{'finish_reason':'length','message':{'content':'{}'}}]}, {'choices':[{'finish_reason':'stop','message':{'content':'not JSON'}}]}])
def test_groq_incomplete_or_invalid(data):
    with pytest.raises(PlannerError) as exc:
        call(lambda req: httpx.Response(200,json=data))
    assert exc.value.status == 502
