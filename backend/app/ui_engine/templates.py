"""Deterministic v1 interface templates; no execution or permission mutation."""

def build_interface(device_id, mode, capabilities):
    titles = {'overview': 'Development workspace', 'launch': 'Application launcher', 'status': 'Device overview'}
    nodes = [{'id': 'intro', 'type': 'text', 'text': 'Controls adapt to the selected device and its permissions.'},
             {'id': 'connection', 'type': 'status', 'label': 'Connection'}]
    for cap in capabilities:
        action = cap.action
        if action == 'open_application' and mode in ('overview', 'launch'):
            prop = cap.parameters.model_json_schema()['properties']['application']
            apps = prop.get('enum') or [prop['const']]
            for i, app in enumerate(apps):
                nodes.append({'id': f'launch_{i}', 'type': 'button', 'label': cap.label,
                              'action': {'capability': action, 'parameters': {'application': app}}})
        elif action == 'get_device_status' and mode in ('overview', 'status'):
            nodes.append({'id': 'inspect', 'type': 'button', 'label': 'Check device status',
                          'action': {'capability': action, 'parameters': {}}})
    nodes.append({'id': 'activity', 'type': 'activity', 'label': 'Latest task'})
    return {'version': 1, 'device_id': device_id, 'title': titles[mode], 'components': nodes}
