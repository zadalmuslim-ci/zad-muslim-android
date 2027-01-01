MUTAMMIM cycle=393 at=2027-01-01T18:59:59+00:00 tree_sha=9c91a504
RATE closed_evidence=5 total=123 rate=4.07 prev=4.07 delta=+0.00 new_evidence=0 inflation_blocked=0 verdict=ESCALATE_MOHAMED+FAIL_STUCK_NUMBER+FAIL_NO_OUTPUT
DELIVERY conditions=14 yes=3 no=11 deliver=NO
COND id=build yes=NO code=EMPTY_INPUTS inputs=0.0 APK_BYTES=0.0; BUILD_EXIT=-1.0; INPUTS=0.0; WHY=APK_BUILD_NOT_AUTHORIZED; exit=0
COND id=screens_open yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REGISTRY; exit=0
COND id=no_empty_screens yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SCREENS_EMPTY=0.0; SCREENS_NO_CONTENT=0.0; SCREENS_OPENED=0.0; SCREENS_REGISTERED=0.0; WHY=NO_REGISTRY; exit=0
COND id=no_dupe_ids yes=YES code=OK inputs=119.0 DUPES=0.0 ==0 OK
COND id=main_tests_green yes=NO code=PROBE_TIMEOUT inputs=MISSING exit=124; 
COND id=no_open_na yes=YES code=OK inputs=153 open_na=0
COND id=no_overdue_fail yes=YES code=OK inputs=153 overdue=0 fail=0
COND id=no_jank yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; JANK_FRAMES=0.0; JANK_FREEZE_MS=0.0; WHY=NO_PERF_REPORT; exit=0
COND id=no_dead_error yes=NO code=EMPTY_INPUTS inputs=0.0 ERRORS_LIST=-; ERRORS_NO_NEXT_STEP=0.0; ERRORS_TOTAL=0.0; INPUTS=0.0; exit=0
COND id=text_sourced yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; TEXTS_LIST=-; TEXTS_NO_SOURCE=0.0; TEXTS_TOTAL=0.0; exit=0
COND id=no_empty_sections yes=NO code=NO inputs=3870.0 BID_EMPTY_SECTIONS=761.0 ==0 NO
COND id=spelling_content yes=NO code=EMPTY_INPUTS inputs=0.0 INPUTS=0.0; SPELLING_ERRORS=0.0; SPELLING_WORDS=0.0; WHY=NO_DICT; exit=0
COND id=no_orphans yes=NO code=PROBE_ERROR inputs=1405.0 exit=1; FILES=1405.0; INPUTS=1405.0; ORPHAN_FILES=1.0; ORPHAN_LIST=ic_close_96; RESERVED_DRAWABLES=0.0; SCREENS=0.0; SCREENS_NO_ROUTE=0.0; UNDECLARED_VOLUMES=11.0; VOLUME_PATHS_OK=0.0; WHY=INVALID_DRAWABLE_RESERVATIONS,VOLUME_PATH_AUDIT_FAILED,NO_SCREEN_ROUTE_REGISTRY
COND id=decisions_written yes=NO code=NO inputs=119.0 DECISIONS_INCOMPLETE=1.0 ==0 NO
COUNTS open=86 closed=18 fail=0 na=0 hold=0 decision=0 overdue=30 reassigned=30 rollback=0 blocked_owners=0 no_probe=79 dup_ids=0
DISPATCH assigned=0 idle_owners=15 active_owners=3 independent_ready=30 dependency_ordered=8
WASTE minutes=225 unit=owner_minutes definition=cycle_interval_minutes × عدد الملاك اللي مالهمش بند جاهز owners=15 target=0
WASTE|owner=agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9S814EZWWRJ3C2M29YRD6XD|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9SA46N8C91VSY2G6QF1HPZ1|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9Q9M064PVSJXG3XY8N93V3Z|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9SAC8ZAZDKQM6FCK6ZNETZM|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9Q28Q06JDKDK65951H0ZMVX|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9S841RSN59FE8HHK1X3HH19|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9R1R3TCTD4BZ74X38DAA8Q4|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9S81DS1D64Y9CD62Q6YF07N|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9QG8JGH2CQRZYNTJHSRRQ5F|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9Q4W6GGC4X1MF85XFKDSB7G|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9S7RBXF1C7Y1MZY9405V8C6|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9RZ0G4JHMRWHWTRZGY17F20|minutes=15|reason=no_ready_item
WASTE|owner=agent-01M9S9WMBCB70K70WJ69MZ2B24|minutes=15|reason=no_ready_item
WASTE|owner=main|minutes=15|reason=no_ready_item
ESCALATIONS n=0
EFFORT probes=16 agents_active=3 dispatched=0 OUTPUT closed=0 rate=4.07 ratio=0.00
PARALLEL agents=3 independent=30 serial_forced=23 waiting_on_agent=0 unclaimed_ready=23
CYCLE_DELTA changed=0 broke=0 reverted=0 dispatched=0 escalated=0

OPEN|id|owner|deadline|status|severity|probe|source
D-02|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-03|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-04|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-05|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-06|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-07|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-08|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-09|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-10|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-11|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-12|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-13|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-14|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-16|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-17|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-18|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-19|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-21|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-22|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-23|agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-25|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-26|main|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-27|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-28|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
D-29|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED||-|tools/defects/library-audit.tsv
M-01|main|2026-12-20T00:00:00+02:00|REASSIGNED|P1|python3 -c "import sys,json,datetime;sys.path.insert(0,'tool|mutammim:p02
M-02|main|2026-12-20T00:00:00+02:00|REASSIGNED|P0|python3 -c "import glob,re;bad=[f for f in glob.glob('.githu|mutammim:workflow-rule
M-03|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043
M-04|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043
M-05|agent-01M9Q28Q06JDKDK65951H0ZMVX|2026-12-21T00:00:00+02:00|REASSIGNED|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043
D-02-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-03-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9QP
D-04-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9QP
D-05-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9QP
D-06-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9QP
D-07-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-08-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-09-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-10-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-11-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-12-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-13-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-14-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-16-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-17-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-18-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-19-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-21-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9SA
D-22-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-23-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9QG
D-25-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-26-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=main
D-27-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9Q2
D-28-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9Q2
D-29-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN||-|tools/defects/library-audit.tsv|reassigned_from=agent-01M9Q2
M-01-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN|P1|python3 -c "import sys,json,datetime;sys.path.insert(0,'tool|mutammim:p02|reassigned_from=main
M-02-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN|P0|python3 -c "import glob,re;bad=[f for f in glob.glob('.githu|mutammim:workflow-rule|reassigned_from=main
M-03-r1|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|2027-01-01T21:59:59+00:00|OPEN|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043|reassigned_from=agent-01M9Q28Q06JDKDK65951H0ZMVX
M-04-r1|agent-01M9S7DX15PQNZD96FXCVTXKM3|2027-01-01T21:59:59+00:00|OPEN|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043|reassigned_from=agent-01M9Q28Q06JDKDK65951H0ZMVX
M-05-r1|agent-01M9SA4YPPXQX4300XQRZDF9ZS|2027-01-01T21:59:59+00:00|OPEN|P2|python3 -c "import json;g=open('app/src/main/java/com/zadmus|DEC-2043|reassigned_from=agent-01M9Q28Q06JDKDK65951H0ZMVX

CLOSED|id|evidence
D-01|verified=1 · مقيس 2026-12-14 على 051783b+1f39e53: G111_PASS=1 (كان 0) · مفاتيح يتيمة=0 (كان 3: home · imam169 · mnq) · معروض=277 · مخزون=3 · gate_snap_keys بقى يفشل على المفتاح اليتيم بدل ما يطبعه، وا
D-15|verified=1 · G85_PASS=1 مقيس 2026-12-14 على 051783b+749cd29 · فاتت المهلة، والمسبار مقيس وأخضر — الحالة تتبع القياس مش الساعة. الحالة كانت FAIL لأن المهلة عدّت مش لأن العيب موجود: المسبار بيعدّي على ا
D-20|verified=1 · SCAN_HITS=0 مقيس 2026-12-14 على 051783b+749cd29 · فاتت المهلة، والمسبار مقيس وأخضر — الحالة تتبع القياس مش الساعة. الحالة كانت FAIL لأن المهلة عدّت مش لأن العيب موجود: المسبار بيعدّي على 
BID-DELETE-QUESTION|verified=1 · bid_index.js في الشجرة=0 · data/bid/=0 · Assets.bid=1 (تعليق Screens.kt:233) · Security.kt:246 قايمة أسماء + :333 مسار باك اختياري (مش قراءة أصول) · bidaya REMOVED في SCREENS_BASELINE.tsv

EVENTS|id|event|owner|detail
-|INVALID_NO_DEADLINE|-|n=118 default_deadline=2026-12-21T00:00:00+02:00 ids=READER-PAPERTONE-UNWIRED,G54,G50,G56,G57,G58,G63,G64,G65,G68,G69,G79,G80,G81,G82,G83,G84,G86,G99,G100
D-02|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-03|REASSIGN|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-04|REASSIGN|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-05|REASSIGN|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-06|REASSIGN|agent-01M9QP4NX7KGG5YRP5X0JQWEAF|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-07|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-08|REASSIGN|main|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-09|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-10|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-11|REASSIGN|main|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-12|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-13|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-14|REASSIGN|main|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-16|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-17|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-18|REASSIGN|main|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-19|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-21|REASSIGN|agent-01M9SA4YPPXQX4300XQRZDF9ZS|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-22|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-23|REASSIGN|agent-01M9QGMXY4Z3B5BGMMKSZZ0A0F|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-25|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-26|REASSIGN|main|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
D-27|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
D-28|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
D-29|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
M-01|REASSIGN|main|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
M-02|REASSIGN|main|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
M-03|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9QP4NX7KGG5YRP5X0JQWEAF new_deadline=2027-01-01T21:59:59+00:00
M-04|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9S7DX15PQNZD96FXCVTXKM3 new_deadline=2027-01-01T21:59:59+00:00
M-05|REASSIGN|agent-01M9Q28Q06JDKDK65951H0ZMVX|new_owner=agent-01M9SA4YPPXQX4300XQRZDF9ZS new_deadline=2027-01-01T21:59:59+00:00
-|DAEMON_STALE|daemon|gap_minutes=455
-|METHOD_CHANGE_REQUIRED|main|effort_probes=16 output_closed=0 streak=383
