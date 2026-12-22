package com.example.hormestaskmanager.ui.main

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.hormestaskmanager.R
import com.example.hormestaskmanager.ui.theme.HormesTaskManagerTheme
import kotlinx.coroutines.launch

/** The three swipeable lists. Their content arrives in M4–M6. */
enum class MainPage(@StringRes val title: Int, @StringRes val empty: Int) {
  TODAY(R.string.tab_today, R.string.empty_today),
  ONE_TIME(R.string.tab_one_time, R.string.empty_one_time),
  GOOD_TO_DO(R.string.tab_good_to_do, R.string.empty_good_to_do),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(modifier: Modifier = Modifier) {
  val pages = MainPage.entries
  val pagerState = rememberPagerState { pages.size }
  val scope = rememberCoroutineScope()

  Scaffold(
    modifier = modifier,
    topBar = {
      Column {
        CenterAlignedTopAppBar(
          title = { Text(stringResource(R.string.app_name)) },
          colors =
            TopAppBarDefaults.topAppBarColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        )
        PrimaryTabRow(selectedTabIndex = pagerState.currentPage) {
          pages.forEachIndexed { index, page ->
            Tab(
              selected = pagerState.currentPage == index,
              onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
              text = { Text(stringResource(page.title)) },
            )
          }
        }
      }
    },
  ) { innerPadding ->
    HorizontalPager(state = pagerState, modifier = Modifier.padding(innerPadding).fillMaxSize()) {
      index ->
      EmptyPage(pages[index])
    }
  }
}

@Composable
private fun EmptyPage(page: MainPage) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(stringResource(page.empty), style = MaterialTheme.typography.bodyLarge)
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  HormesTaskManagerTheme { MainScreen() }
}
