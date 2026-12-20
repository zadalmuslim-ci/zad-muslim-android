/* جميع الحقوق محفوظة — دار حمزة للنشر والتوزيع */
/* © زاد المسلم · 2026 */
package com.zadmuslim.app2

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId

/**
 * تاجات التست بتبان لـ`uiautomator`.
 *
 * من غير `testTagsAsResourceId`، تاجات Compose مش بتبان بره عملية التطبيق، فهارنس الزراير
 * (و`nav.tsv`) بيرجّع `NOT_FOUND` لكل عنصر. بيتحط مرة واحدة على جذر التطبيق.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modifier.testTagsAsResourceIds(): Modifier = semantics { testTagsAsResourceId = true }
