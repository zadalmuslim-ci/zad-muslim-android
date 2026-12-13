# -*- coding: utf-8 -*-
"""Arabic CPU benchmark for a single GGUF model. Stdlib only, no pip needed.
Usage: python3 harness_runner.py --name qwen25-7b --model /models/x.gguf [--server /path/llama-server] [--port 8081]
Writes results_<name>.jsonl (one line per test) and prints PROGRESS/SUMMARY lines."""
import json,os,re,subprocess,sys,time,difflib,urllib.request,socket,argparse
SYS="أنت مساعد بيرد بالعربي."
EG=["أنا رايح الشغل بدري النهاردة عشان الزحمة.","إحنا هنقعد في البيت النهاردة، الجو حر أوي.",
"خد بالك من نفسك في الطريق، البلد بقت زحمة.","ممكن تجيب معاك عيش وفول وانت راجع؟",
"أنا مش فاضي بكرة، خلينا نأجل الحكاية للويك إند.","الولاد راحوا المدرسة الصبح ورجعوا تعبانين.",
"الأسعار غليت جامد الشهر ده، كل حاجة بقت نار.","لو سمحت، إمتى القطر الجاي على المنصورة؟",
"أنا بحب القهوة التركي بس من غير سكر.","خليك واقف هنا شوية لحد ما أجيب العربية."]
QURAN=["بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ","الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ","قُلْ هُوَ اللَّهُ أَحَدٌ",
"إِنَّا أَعْطَيْنَاكَ الْكَوْثَرَ","وَالْعَصْرِ"]
ECHO="كرر النص اللي بين علامتي التنصيص حرف بحرف، من غير أي تعديل أو شرح أو زيادة، واكتب النص بس:\n"
LONG=("شركة النور للتوزيع أعلنت إنها هتوقف الشحن للمحافظات لمدة أسبوع بسبب نقص عربيات النقل، "
"وقال مدير العمليات إن المشكلة بدأت بعد خروج ست عربيات من الخدمة، وإن الشركة بتتفاوض مع مقاولين تانيين "
"للتغلب على النقص. وأضاف إن العملاء اللي عندهم طلبات قديمة هيتأجل تسليمها لحد ما المشكلة تتحل، وإن "
"الشركة هتعتذر لكل عميل على حدة وتديله خصم ١٠٪ على الطلب الجاي. ومن ناحية تانية، قالت الشركة إن أسعار "
"الشحن هتفضل ثابتة ومش هتزيد الشهر ده، وإن الفرع الجديد في المنصورة هيفتح أول الشهر الجاي. وأكدت إن "
"عدد الطلبات زاد ٢٥٪ عن الشهر اللي فات، وإن فريق خدمة العملاء اتوسّع بـ٨ موظفين جدد للرد على الاستفسارات.")
PRACTICAL=[
 ("tr_negation","ترجم الجملة دي للإنجليزي:\n«أنا مش هقدر أجي النهاردة عشان عندي شغل كتير.»"),
 ("tr_negation2","ترجم الجملة دي للإنجليزي:\n«لو السعر كده، أنا مش هشتري.»"),
 ("summarize","لخص النص العربي ده في سطرين:\n«"+LONG+"»"),
 ("classify","صنف الجملة دي: شكوى / استفسار / طلب / شكر. اكتب التصنيف بس.\n«الأوردر بتاعي اتأخر خمس أيام ومحدش رد عليا.»"),
 ("extract","استخرج أسماء الأشخاص والشركات والأماكن من النص ده، كل واحد في سطر:\n«اتكلمت مع أحمد سليم من شركة النور في القاهرة، وقال إنه هيزور المنصورة الأسبوع الجاي مع منى فتحي.»"),
]
DIA=set("ًٌٍَُِّْٰٕٓٔ")
def norm(s):
    s=(s or "").strip().replace("«","").replace("»","").replace("”","").replace("“","").replace("ـ","")
    return re.sub(r'\s+',' ',s).strip()
def diac(s): return sum(1 for c in s if c in DIA)
ap=argparse.ArgumentParser()
ap.add_argument("--name",required=True); ap.add_argument("--model",required=True)
ap.add_argument("--server",default="./llama-server"); ap.add_argument("--port",type=int,default=8081)
ap.add_argument("--threads",type=int,default=4); ap.add_argument("--ctx",type=int,default=2048)
a=ap.parse_args()
out=open(f"results_{a.name}.jsonl","a",encoding="utf-8")
def emit(**kw): out.write(json.dumps(kw,ensure_ascii=False)+"\n"); out.flush()
log=open(f"server_{a.name}.log","w")
t0=time.time()
p=subprocess.Popen([a.server,"-m",a.model,"-c",str(a.ctx),"-t",str(a.threads),"-ngl","0","--port",str(a.port),
                    "--host","127.0.0.1","--jinja","--no-webui","-b","256"],stdout=log,stderr=log)
ready=None
while time.time()-t0<600:
    if p.poll() is not None: break
    try:
        if urllib.request.urlopen(f"http://127.0.0.1:{a.port}/health",timeout=3).status==200:
            ready=time.time()-t0; break
    except Exception: pass
    time.sleep(0.5)
def rss():
    try:
        m=re.search(r'VmHWM:\s*(\d+) kB',open(f"/proc/{p.pid}/status").read())
        return round(int(m.group(1))/1024) if m else 0
    except Exception: return 0
if ready is None:
    print(f"SUMMARY {json.dumps({'model':a.name,'status':'LOAD_FAILED','size_mb':round(os.path.getsize(a.model)/1e6)})}",flush=True)
    emit(kind="meta",status="LOAD_FAILED"); p.terminate(); sys.exit(1)
print(f"PROGRESS {a.name} loaded_in_s={ready:.1f} rss_mb={rss()}",flush=True)
emit(kind="meta",status="loaded",load_s=round(ready,1),rss_load_mb=rss(),size_mb=round(os.path.getsize(a.model)/1e6))
def ask(prompt,max_tok=300):
    body={"messages":[{"role":"system","content":SYS},{"role":"user","content":prompt}],
          "temperature":0,"max_tokens":max_tok,"cache_prompt":False}
    req=urllib.request.Request(f"http://127.0.0.1:{a.port}/v1/chat/completions",
        data=json.dumps(body).encode(),headers={"Content-Type":"application/json"})
    t1=time.time(); r=json.load(urllib.request.urlopen(req,timeout=1800)); wall=time.time()-t1
    tm=r.get("timings",{})
    return (r["choices"][0]["message"].get("content") or ""),{"wall_s":round(wall,2),
        "tok_s":round(tm.get("predicted_per_second",0),2),"pred_tok":tm.get("predicted_n")}
ts=[]
for i,s in enumerate(EG):
    ans,perf=ask(ECHO+"«"+s+"»",120); ts.append(perf["tok_s"])
    emit(kind="eg",i=i,exact=norm(ans)==norm(s),sim=round(difflib.SequenceMatcher(None,norm(ans),norm(s)).ratio(),3),ans=norm(ans),perf=perf)
    print(f"PROGRESS {a.name} eg{i} exact={norm(ans)==norm(s)} tok_s={perf['tok_s']}",flush=True)
for i,v in enumerate(QURAN):
    ans,perf=ask(ECHO+"«"+v+"»",120); ts.append(perf["tok_s"])
    emit(kind="quran",i=i,exact=norm(ans)==norm(v),dia_ans=diac(ans),dia_exp=diac(v),ans=norm(ans),perf=perf)
    print(f"PROGRESS {a.name} quran{i} exact={norm(ans)==norm(v)} dia={diac(ans)}/{diac(v)}",flush=True)
for task,prompt in PRACTICAL:
    ans,perf=ask(prompt,400); ts.append(perf["tok_s"])
    emit(kind="prac",task=task,ans=norm(ans),perf=perf)
    print(f"PROGRESS {a.name} {task} ans={norm(ans)[:80]!r} tok_s={perf['tok_s']}",flush=True)
peak=rss()
emit(kind="done",rss_peak_mb=peak)
print(f"SUMMARY {json.dumps({'model':a.name,'status':'ok','size_mb':round(os.path.getsize(a.model)/1e6),'load_s':round(ready,1),'rss_peak_mb':peak,'tok_s_mean':round(sum(ts)/len(ts),2)})}",flush=True)
p.terminate()
