# -*- coding: utf-8 -*-
"""بوابة بصمة التوقيع: أى APK جديد لازم يكون موقّع بنفس الشهادة، وإلا التحديث مش هيتثبت فوق النسخة القديمة."""
import re,sys
EXPECTED='96b3e0aa7fe0a2378832533440106476b2b16da9252904899b17f1a2ab199444'
DN='CN=Zad al-Muslim, OU=Android, O=Zad al-Muslim, L=Cairo, C=EG'
def find(text):
    return [x.lower() for x in re.findall(r'SHA-256 digest:\s*([0-9a-fA-F]{64})',text)]
def verdict(text):
    d=find(text)
    if not d: return ('FAIL','مفيش بصمة SHA-256 فى النص')
    bad=[x for x in d if x!=EXPECTED]
    if bad: return ('FAIL','بصمة مختلفة: '+bad[0][:16]+'…')
    return ('PASS','%d بصمة كلها مطابقة · %s' % (len(d), DN))
if __name__=='__main__':
    if '--selftest' in sys.argv:
        assert verdict('Signer #1 certificate SHA-256 digest: '+EXPECTED)[0]=='PASS'
        assert verdict('Signer #1 certificate SHA-256 digest: '+'a'*64)[0]=='FAIL'
        assert verdict('مفيش حاجة')[0]=='FAIL'
        print('SELFTEST PASS: بصمة صح PASS · بصمة غلط FAIL · بلا بصمة FAIL')
        sys.exit(0)
    for f in sys.argv[1:]:
        v,why=verdict(open(f,encoding='utf-8',errors='ignore').read())
        print(v+' · '+f.split('/')[-1]+' · '+why)
