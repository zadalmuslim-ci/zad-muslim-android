MUTAMMIM cycle=1 at=2026-12-12T23:43:14+00:00 tree_sha=0743b194
RATE closed_evidence=0 total=86 rate=0.00 prev=NA delta=NA new_evidence=0 inflation_blocked=0 verdict=OK
DELIVERY conditions=14 yes=3 no=11 deliver=NO
COND id=build yes=NO code=NO inputs=1.0 BUILD_EXIT=1.0 ==0 NO; APK_BYTES=0.0 >0 NO
COND id=screens_open yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REGISTRY; exit=0
COND id=no_empty_screens yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REGISTRY; exit=0
COND id=no_dupe_ids yes=YES code=OK inputs=119.0 DUPES=0.0 ==0 OK
COND id=main_tests_green yes=NO code=NO inputs=1.0 TESTS_FAILED=16.0 ==0 NO
COND id=no_open_na yes=YES code=OK inputs=86 open_na=0
COND id=no_overdue_fail yes=NO code=NO inputs=86 overdue=0 fail=7
COND id=no_jank yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; JANK_FRAMES=0.0; JANK_FREEZE_MS=0.0; WHY=NO_PERF_REPORT; exit=0
COND id=no_dead_error yes=NO code=EMPTY_INPUTS inputs=0.0 ERRORS_LIST=-; ERRORS_NO_NEXT_STEP=0.0; ERRORS_TOTAL=0.0; INPUTS=0.0; exit=0
COND id=text_sourced yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; TEXTS_LIST=-; TEXTS_NO_SOURCE=0.0; TEXTS_TOTAL=0.0; exit=0
COND id=no_empty_sections yes=NO code=EMPTY_INPUTS inputs=0.0 BID_CHARS=0.0; BID_EMPTY_SECTIONS=0.0; BID_PARTS=0.0; BID_SECTIONS=0.0; INPUTS=0.0; exit=0
COND id=spelling_content yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SPELLING_ERRORS=0.0; SPELLING_WORDS=0.0; WHY=NO_DICT; exit=0
COND id=no_orphans yes=NO code=NO inputs=113.0 ORPHAN_FILES=1.0 ==0 NO; SCREENS_NO_ROUTE=0.0 ==0 OK
COND id=decisions_written yes=YES code=OK inputs=53.0 DECISIONS_INCOMPLETE=0.0 ==0 OK
COUNTS open=10 closed=0 fail=7 na=0 hold=11 decision=0 overdue=0 reassigned=0 rollback=0 blocked_owners=3 no_probe=86 dup_ids=0
DISPATCH assigned=6 idle_owners=26 active_owners=6 independent_ready=10 dependency_ordered=0
WASTE minutes=390 owners=26 target=0
WASTE|owner=agent-01M9NJRX2QCG06QQGBC8SBMKT7|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9HWE2V896QYPK3AFGYH1CYE|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9P52BDMQX6D979G3TSMHFF3|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9P527KCCQG1F02MYC4TZ2F3|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9P5249TKJPBAHVD0T2DJFN5|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9P520N8SRPVY210CRPGH8RE|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9NJDQ8M90HW30R310FDAYWB|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9NJ8061GJAZ2BTXEQ6P6SES|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M8EQS55MFJ5T64RJF5DF7VHJ|minutes=15|reason=no_ready_item
WASTE|owner=وكيل التصميم|minutes=15|reason=no_ready_item
WASTE|owner=وكيل الحزم|minutes=15|reason=no_ready_item
WASTE|owner=صاحب الشجرة|minutes=15|reason=no_ready_item
WASTE|owner=وكيل المحتوى|minutes=15|reason=no_ready_item
WASTE|owner=وكيل الاستخراج|minutes=15|reason=no_ready_item
WASTE|owner=وكيل الشاشات|minutes=15|reason=no_ready_item
WASTE|owner=قرار محمد|minutes=15|reason=no_ready_item
WASTE|owner=main|minutes=15|reason=blocked_owner_no_evidence
WASTE|owner=وكيل الأمان|minutes=15|reason=blocked_owner_no_evidence
WASTE|owner=task:build|minutes=15|reason=failed_item_needs_owner
WASTE|owner=وكيل الريبو|minutes=15|reason=no_ready_item
WASTE|owner=وكيل الإصلاح (شاشة) + وكيل المسحة (تلقائي)|minutes=15|reason=no_ready_item
WASTE|owner=الـCI|minutes=15|reason=no_ready_item
WASTE|owner=وكيل المكتبة|minutes=15|reason=no_ready_item
WASTE|owner=محمد|minutes=15|reason=no_ready_item
WASTE|owner=محتوى|minutes=15|reason=no_ready_item
WASTE|owner=وكيل البناء|minutes=15|reason=no_ready_item
ESCALATIONS n=18
ESCALATE|D-01|main|FAIL|—
ESCALATE|D-03|وكيل الأمان|HOLD|—
ESCALATE|D-04|وكيل الأمان|HOLD|—
ESCALATE|D-05|وكيل الأمان|HOLD|—
ESCALATE|D-06|وكيل الأمان|FAIL|—
ESCALATE|D-08|main|HOLD|—
ESCALATE|D-10|main|HOLD|—
ESCALATE|D-11|main|HOLD|—
ESCALATE|D-12|main|HOLD|—
ESCALATE|D-13|main|HOLD|—
ESCALATE|D-14|main|HOLD|—
ESCALATE|D-15|main|FAIL|—
ESCALATE|D-16|main|HOLD|—
ESCALATE|D-17|main|HOLD|—
ESCALATE|D-18|main|FAIL|—
ESCALATE|D-20|main|FAIL|—
ESCALATE|D-22|main|FAIL|—
ESCALATE|D-23|task:build|FAIL|
EFFORT probes=12 agents_active=6 dispatched=6 OUTPUT closed=0 rate=0.00 ratio=0.00
PARALLEL agents=6 independent=10 serial_forced=4 waiting_on_agent=0 unclaimed_ready=4
CYCLE_DELTA changed=0 broke=0 reverted=7 dispatched=6 escalated=18

OPEN|id|owner|deadline|status|severity|probe|source
D-01|main||FAIL||-|-
D-02|وكيل جيت هاب||OPEN||-|-
D-03|وكيل الأمان||HOLD||-|-
D-04|وكيل الأمان||HOLD||-|-
D-05|وكيل الأمان||HOLD||-|-
D-06|وكيل الأمان||FAIL||-|-
D-07|وكيل الواجهة||OPEN||-|-
D-08|main||HOLD||-|-
D-09|وكيل الواجهة||OPEN||-|-
D-10|main||HOLD||-|-
D-11|main||HOLD||-|-
D-12|main||HOLD||-|-
D-13|main||HOLD||-|-
D-14|main||HOLD||-|-
D-15|main||FAIL||-|-
D-16|main||HOLD||-|-
D-17|main||HOLD||-|-
D-18|main||FAIL||-|-
D-19|وكيل الكوربس||OPEN||-|-
D-20|main||FAIL||-|-
D-21|وكيل المراجعة||OPEN||-|-
D-22|main||FAIL||-|-
D-23|task:build||FAIL||-|-
D-25|agent||OPEN||-|-
D-26|agent||OPEN||-|-
D-27|content||OPEN||-|-
D-28|content||OPEN||-|-
D-29|content||OPEN||-|-

CLOSED|id|evidence

EVENTS|id|event|owner|detail
D-01|ROLLBACK_NO_EVIDENCE|main|-
D-06|ROLLBACK_NO_EVIDENCE|وكيل الأمان|-
D-15|ROLLBACK_NO_EVIDENCE|main|-
D-18|ROLLBACK_NO_EVIDENCE|main|-
D-20|ROLLBACK_NO_EVIDENCE|main|-
D-22|ROLLBACK_NO_EVIDENCE|main|-
D-23|ROLLBACK_NO_EVIDENCE|task:build|-
D-03|HOLD_OWNER_BLOCKED|وكيل الأمان|-
D-04|HOLD_OWNER_BLOCKED|وكيل الأمان|-
D-05|HOLD_OWNER_BLOCKED|وكيل الأمان|-
D-08|HOLD_OWNER_BLOCKED|main|-
D-10|HOLD_OWNER_BLOCKED|main|-
D-11|HOLD_OWNER_BLOCKED|main|-
D-12|HOLD_OWNER_BLOCKED|main|-
D-13|HOLD_OWNER_BLOCKED|main|-
D-14|HOLD_OWNER_BLOCKED|main|-
D-16|HOLD_OWNER_BLOCKED|main|-
D-17|HOLD_OWNER_BLOCKED|main|-
D-21|DISPATCH|وكيل المراجعة|severity=
D-02|DISPATCH|وكيل جيت هاب|severity=
D-07|DISPATCH|وكيل الواجهة|severity=
D-19|DISPATCH|وكيل الكوربس|severity=
D-25|DISPATCH|agent|severity=
D-27|DISPATCH|content|severity=
