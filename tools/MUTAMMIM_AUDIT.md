# تراجع الخواص بند بند

PROPS total=48 gates_pass=64 tests_run=64

id|الخاصية|اتبنت فين|البوابة|البوابة بتعدي|الكاناري بيمسك
P01|مسح دوري ١٥ دقيقة لكل بند انطلق ولم يُنجز من سجل واحد|.github/workflows/mutammim.yml:5|t_cycle_interval_is_15_minutes_and_ci_runs_it|PASS|PASS
P02|كل بند له مالك ومهلة، وتعدي المهلة = نزع ملكية ومالك جديد|tools/mutammim.py:427|t_overdue_first_miss_reassigns_owner|PASS|PASS
P03|مفيش إقفال بلا دليل مقيس (تست فاشل قبل/ناجح بعد، أو رقم، أو سكرين)|tools/mutammim.py:223|t_close_refused_without_probe|PASS|PASS
P04|N/A أو SKIP بلا سبب مكتوب = FAIL|tools/mutammim.py:454|t_na_without_reason_fails|PASS|PASS
P05|رقم إنجاز واحد لكل دورة، ممنوع يطلع بلا دليل جديد|tools/mutammim.py:596|t_rate_never_rises_without_new_evidence|PASS|PASS
P06|بوابة منع رجوع: كل إصلاح معاه تست، ولو العيب رجع البوابة تفشل بالرقم|tools/mutammim.py:536|t_regression_reopens_item_and_fails_gate|PASS|PASS
P07|التسليم مرفوض لو شرط واحد ناقص|tools/mutammim.py:705|t_delivery_yes_only_when_seven_yes|PASS|PASS
P08|تقرير الدورة: المفتوح بمالكه ومهلته، والمقفول بدليله، والرقم|tools/mutammim.py:757|t_report_is_numbers_only|PASS|PASS
P09|تعدي المهلة مرتين = FAIL نهائي، مفيش تمديد تالت|tools/mutammim.py:427|t_overdue_second_miss_fails_no_third_extension|PASS|PASS
P10|رقم متكرر دورتين بلا دليل جديد = FAIL مش مستقر|tools/mutammim.py:613|t_stuck_number_two_cycles_is_fail|PASS|PASS
P11|بلاغ «تم» بلا دليل = تراجع كامل للشغل وإيقاف المالك|tools/mutammim.py:473|t_claim_only_close_is_rolled_back|PASS|PASS
P12|بوابة على خريطة فاضية أو مدخلات صفر = FAIL|tools/mutammim.py:193|t_zero_inputs_is_fail_not_pass|PASS|PASS
P13|نفس البند N/A مرتين = FAIL|tools/mutammim.py:466|t_na_with_reason_survives_one_cycle_then_fails|PASS|PASS
P14|التسليم مرفوض لو شرط واحد من الشروط ناقص (لا استثناء)|tools/mutammim.py:727|t_delivery_no_with_open_na_or_overdue|PASS|PASS
P15|المتمم بيفحص نفسه: ٣ دورات بلا تغيير في الرقم = تصعيد لمحمد|tools/mutammim.py:611|t_three_stuck_cycles_escalate_to_mohamed|PASS|PASS
P16|كل تقرير أرقام، صفر كلام وصفي|tools/mutammim.py:746|t_report_is_numbers_only|PASS|PASS
P17|صفر وكيل خامل: اللي يخلص بنده بياخد اللي بعده في نفس الدورة|tools/mutammim.py:330|t_owner_takes_next_item_in_same_cycle|PASS|PASS
P18|أي عائق يتصعّد في نفس الدورة اللي اتكشف فيها|tools/mutammim.py:346|t_blocker_escalates_same_cycle|PASS|PASS
P19|البنود المستقلة بتشتغل متوازية، والترتيب للمترتب فعلاً بس|tools/mutammim.py:681|t_independent_items_run_in_parallel|PASS|PASS
P20|صفر انتظار: المستني حاجة شغال على حاجة تانية|tools/mutammim.py:382|t_blocked_owner_works_another_item|PASS|PASS
P21|النعومة شرط تسليم: صفر تجميد · صفر شاشة فاضية · صفر رسالة خطأ بلا خطوة|tools/mutammim_probes.py:232|t_delivery_no_on_jank_or_dead_error|PASS|PASS
P22|كل دورة بتطلع رقم الوقت الضايع بالدقايق وسببه ومالكه|tools/mutammim.py:393|t_waste_minutes_counted_with_reason|PASS|PASS
P23|كل نص معاه مصدره، ونص بلا مصدر = FAIL بالاسم|tools/mutammim_probes.py:290|t_delivery_no_on_unsourced_text_or_orphans|PASS|PASS
P24|قسم بمتن فاضي ما يوصلش للمستخدم، والبوابة تفشل بالرقم|tools/mutammim_probes.py:212|t_delivery_no_on_one_empty_screen|PASS|PASS
P25|تدقيق إملائي على المحتوى كله وبوابة تمنع الرجوع|tools/mutammim_probes.py:305|t_delivery_no_on_spelling_or_undocumented_decision|PASS|PASS
P26|صفر ملف يتيم وصفر شاشة بلا مسار|tools/mutammim_probes.py:330|t_delivery_no_on_unsourced_text_or_orphans|PASS|PASS
P27|صفر تكرار: معرّف واحد وشاشة واحدة والنص في مكان واحد|tools/mutammim_probes.py:112|t_delivery_no_on_duplicate_id|PASS|PASS
P28|كل عيب له سبب جذري مكتوب والإصلاح مربوط بالسبب|tools/mutammim.py:477|t_close_refused_without_root_cause|PASS|PASS
P29|كل إصلاح معاه تست + كاناري بيثبت إن التست بيمسك|tools/mutammim.py:847|t_canary_that_catches_nothing_is_refused|PASS|PASS
P30|كل قرار معماري مكتوب بسببه وبالبديل المرفوض|tools/mutammim_probes.py:354|t_delivery_no_on_spelling_or_undocumented_decision|PASS|PASS
P31|كل دورة تسجّل: اتغيّر إيه، اتكسر إيه، اترجع إيه|tools/mutammim.py:793|t_report_records_changed_broke_reverted|PASS|PASS
P32|كل خاصية ليها بوابة في الكود، والخاصية بلا بوابة تتسمّى في الناقص|tools/mutammim.py:1172|t_property_without_gate_is_named_missing|PASS|PASS
P33|المتمم دايمون، ولو ما رجعش في دورتين يتصعّد لمحمد|tools/mutammim.py:519|t_stale_daemon_escalates|PASS|PASS
P34|سلطة إيقاف: أي دفع أو تسليم يتوقف تلقائيًا لما شرط يفشل|tools/mutammim.py:1085|t_stop_flag_raised_when_delivery_fails|PASS|PASS
P35|تقرير واحد في اليوم: رقم الإنجاز والوقت الضايع والبنود بمالكيها|tools/mutammim.py:1207|t_daily_report_has_three_numbers_only|PASS|PASS
P36|كل بوابة بتتولد مع كاناري، وكاناري بلا مسار = غير مقيسة|tools/mutammim.py:1197|t_property_without_gate_is_named_missing|PASS|PASS
P37|كل رقم بيتقاس مرتين، واختلاف بين القياسين = FAIL|tools/mutammim.py:872|t_close_refused_on_measure_mismatch|PASS|PASS
P38|كل إصلاح بيتراجع من وكيل تاني قبل ما يقفل|tools/mutammim.py:855|t_close_refused_without_independent_review|PASS|PASS
P39|أقصى توازي: كل وكيل على بند مستقل ومفيش وكيل مستني وكيل|tools/mutammim.py:395|t_report_has_parallel_and_serialization_numbers|PASS|PASS
P40|صفر تسلسل غير ضروري: اللي مش مترتب بيتشغّل في نفس اللحظة|tools/mutammim.py:687|t_report_has_parallel_and_serialization_numbers|PASS|PASS
P41|كل دورة تطلع الجهد المبذول مقابل الناتج المقيس، وناتج صفر = تغيير طريقة|tools/mutammim.py:616|t_zero_output_two_cycles_requires_method_change|PASS|PASS
P42|تأجيل مرتين بنفس السبب = تصعيد لمحمد فورًا بالسبب|tools/mutammim.py:460|t_defer_twice_same_reason_escalates|PASS|PASS
P43|كل توقف أو فشل بيبعت إنذار فورًا مش مستني تقرير|tools/mutammim.py:989|t_agent_stopped_raises_alert|PASS|PASS
P44|كل بوابة حمرا = إنذار بالاسم والرقم|tools/mutammim.py:549|t_gate_red_alert_has_name_and_number|PASS|PASS
P45|كل وكيل وقع أو اتوقف = إنذار|tools/mutammim.py:566|t_agent_stopped_raises_alert|PASS|PASS
P46|صمت ٣٠ دقيقة = إنذار المتمم واقف|tools/mutammim.py:505|t_silence_30min_raises_alert|PASS|PASS
P47|كل إنذار بأربعة حقول، وإنذار بلا خطوة = ناقص|tools/mutammim.py:995|t_alert_without_next_step_is_incomplete|PASS|PASS
P48|كل إنذار له حالة ومالك، ومفيش إقفال بالكلام|tools/mutammim.py:1041|t_alert_close_requires_measured_proof|PASS|PASS

TOTAL properties=48 built=48 gated=48 canary_caught=48
