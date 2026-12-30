"""Local contract consistency checks, not a complete OpenAPI conformance validator."""
import re
from pathlib import Path
import yaml
from jsonschema import Draft202012Validator, FormatChecker

doc = yaml.safe_load(Path(__file__).with_name('openapi.yaml').read_text(encoding='utf-8'))
assert doc['openapi'] == '3.1.0'

def resolve(ref):
    assert ref.startswith('#/'), f'External reference is not validated: {ref}'
    value = doc
    for key in ref[2:].split('/'):
        value = value[key.replace('~1', '/').replace('~0', '~')]
    return value

def expand(value):
    if isinstance(value, dict):
        if '$ref' in value:
            return expand({**resolve(value['$ref']), **{k:v for k,v in value.items() if k != '$ref'}})
        return {k:expand(v) for k,v in value.items()}
    if isinstance(value, list):
        return [expand(v) for v in value]
    return value

expanded = expand(doc)
operations, examples = set(), 0
for path, item in expanded['paths'].items():
    for method, op in item.items():
        if method not in {'get','post','put','patch','delete','head','options'}:
            continue
        assert op['operationId'] not in operations
        operations.add(op['operationId'])
        assert op['x-implementation-status'] == 'planned'
        assert op['responses']
        actual = {p['name'] for p in op.get('parameters', []) if p['in']=='path' and p['required']}
        assert actual == set(re.findall(r'\{([^}]+)\}', path)), path
        if path.startswith('/me/') or path.startswith('/guide-imports'):
            assert op['security'] == [{'bearerAuth': []}]

def walk(value):
    global examples
    if isinstance(value, dict):
        if 'schema' in value:
            Draft202012Validator.check_schema(value['schema'])
            if 'example' in value:
                Draft202012Validator(value['schema'], format_checker=FormatChecker()).validate(value['example'])
                examples += 1
        for child in value.values():
            walk(child)
    elif isinstance(value, list):
        for child in value:
            walk(child)

for schema in expanded['components']['schemas'].values():
    Draft202012Validator.check_schema(schema)
walk(expanded)
print(f'PASS: {len(operations)} operations; references, parameters, schemas, {examples} example occurrences verified.')
