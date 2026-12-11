package com.zadmuslim.app2

/**
 * اختيار نص الـprobe لشاشة بتعرض عناصر: أول عنصر نصه غير فاضي وعنوانه غير فاضي.
 *
 * ليه: الشاشات كانت بتاخد `firstOrNull()?.title`، وأول قسم عنوانه فاضي بيخلّي الـprobe يرجّع ""،
 * وتعليق Screens.kt بيعتبر الفاضي فشل، فالشاشة تظهر «تعذّر فتح هذه الشاشة» والمحتوى سليم.
 * الاختيار هنا على النص الأول (اللي بيتعرض فعلاً) وبعدين على العنوان.
 */
internal fun <T> List<T>.probeTitle(text: (T) -> String, title: (T) -> String): String =
    firstOrNull { text(it).isNotBlank() && title(it).isNotBlank() }?.let(title) ?: ""
