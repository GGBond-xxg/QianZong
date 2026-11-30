"""Verify dictionary parity, indexed placeholders and literal key references; stdlib only."""
from pathlib import Path
import json,re
root=Path(__file__).resolve().parents[1]
folder=root/'app/src/main/assets/i18n'
languages={code:json.loads((folder/(code+'.json')).read_text('utf-8')) for code in ['zh-CN','zh-TW','en']}
reference=languages['zh-CN']
for code,values in languages.items():
    assert values.keys()==reference.keys(),f'{code}: missing/extra keys'
    for key,value in values.items():
        assert value.strip(),f'{code}: empty {key}'
        assert set(re.findall(r'\{\d+\}',value))==set(re.findall(r'\{\d+\}',reference[key])),f'{code}: placeholders in {key}'
        if code=='en' and key not in ['language_simplified','language_traditional']:
            assert not re.search(r'[\u4e00-\u9fff]',value),f'en: untranslated {key}'
for path in (root/'app/src/main/java').rglob('*.kt'):
    for key in re.findall(r'\btr\("([^"]+)"',path.read_text('utf-8')):
        assert key in reference,f'{path.name}: missing {key}'
aliases=json.loads((folder/'labels.json').read_text('utf-8'))
assert all(key in reference for key in aliases.values())
print(f'OK: {len(reference)} keys in each of 3 languages; placeholders and source references match.')
