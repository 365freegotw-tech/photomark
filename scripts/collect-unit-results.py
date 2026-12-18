from pathlib import Path
import json,xml.etree.ElementTree as ET
results=[]
for path in sorted(Path('app/build/test-results').glob('test*UnitTest/TEST-*.xml')):
    r=ET.parse(path).getroot()
    results.append(dict(variant=path.parent.name,tests=int(r.attrib['tests']),failures=int(r.attrib['failures']),errors=int(r.attrib['errors']),skipped=int(r.attrib['skipped'])))
assert results and all(r['tests']>=14 and r['failures']==r['errors']==r['skipped']==0 for r in results)
summary={'suites':results,'total_executions':sum(r['tests'] for r in results),'distinct_core_tests':14}
Path('evidence/unit-tests.json').write_text(json.dumps(summary,indent=2)+'\n')
print(json.dumps(summary,indent=2))
