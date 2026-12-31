package com.example.hormestaskmanager.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.domain.RepeatRule
import java.time.LocalDate
import java.time.format.TextStyle

/** A short description, such as "Every 3 days", "Every Monday" or "Mon, Wed, Fri". */
@Composable
fun ruleText(rule: RepeatRule): String {
  val locale = LocalConfiguration.current.locales[0]
  return when (rule) {
    RepeatRule.Daily -> stringResource(R.string.repeat_daily)
    is RepeatRule.TimesPerDay ->
      pluralStringResource(R.plurals.rule_times_per_day, rule.times, rule.times)
    is RepeatRule.TimesPerWeek ->
      pluralStringResource(R.plurals.rule_times_per_week, rule.times, rule.times)
    is RepeatRule.TimesPerMonth ->
      pluralStringResource(R.plurals.rule_times_per_month, rule.times, rule.times)
    is RepeatRule.Weekdays ->
      if (rule.days.size == 1) {
        val day = rule.days.single().getDisplayName(TextStyle.FULL, locale)
        stringResource(R.string.rule_one_weekday, day)
      } else {
        rule.days.sorted().joinToString { it.getDisplayName(TextStyle.SHORT, locale) }
      }
    is RepeatRule.EveryNDays ->
      pluralStringResource(R.plurals.rule_every_n_days, rule.days, rule.days)
    is RepeatRule.AfterCompletion ->
      when (rule.period) {
        RepeatRule.Period.WEEK -> stringResource(R.string.repeat_weekdays)
        RepeatRule.Period.MONTH ->
          pluralStringResource(R.plurals.rule_months, rule.count, rule.count)
        RepeatRule.Period.YEAR -> stringResource(R.string.repeat_yearly)
      }
    is RepeatRule.Monthly -> stringResource(R.string.rule_monthly, rule.dayOfMonth)
    is RepeatRule.EveryNMonths ->
      pluralStringResource(
        R.plurals.rule_every_n_months,
        rule.months,
        rule.months,
        rule.dayOfMonth,
      )
    is RepeatRule.Yearly -> {
      // A leap year, so Feb 29 is valid.
      val date = LocalDate.of(2028, rule.month, rule.dayOfMonth)
      stringResource(R.string.rule_yearly, formatter("dMMMM").format(date))
    }
  }
}
