package com.example

import android.content.Context
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.example.cloud.CloudDriveRepository
import com.example.data.FileRepository
import com.example.data.PreferencesRepository
import com.example.model.TabKind
import com.example.viewmodel.FileManagerViewModel
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppManagerWorkspaceTest {
    @Test fun appManagerIsSingleTabAndRetainsWorkspaceState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vm = FileManagerViewModel(
            appContext = context,
            fileRepository = FileRepository(context),
            preferencesRepository = PreferencesRepository(context),
            cloudDriveRepository = CloudDriveRepository(context)
        )
        try {
            vm.openInstalledAppsTab()
            val originalTab = vm.uiState.value.activeTab
            assertEquals(TabKind.APP_MANAGER, originalTab.kind)
            val state = requireNotNull(vm.installedAppsTabState)
            state.query = "test query"
            state.filter = "Hệ thống"
            state.changeSort("Dung lượng APK")
            val originalScroll = state.listState

            vm.selectTab(0)
            assertEquals(TabKind.HOMEPAGE, vm.uiState.value.activeTab.kind)
            vm.openInstalledAppsTab()
            assertEquals(originalTab.id, vm.uiState.value.activeTab.id)
            assertEquals(1, vm.uiState.value.tabs.count { it.kind == TabKind.APP_MANAGER })
            assertSame(state, vm.installedAppsTabState)
            assertSame(originalScroll, vm.installedAppsTabState?.listState)
            assertEquals("test query", state.query)
            assertEquals("Hệ thống", state.filter)
            assertEquals("Dung lượng APK", state.sort)

            vm.closeTab(vm.uiState.value.activeTabIndex)
            assertNull(vm.installedAppsTabState)
            vm.openInstalledAppsTab()
            assertNotSame(state, vm.installedAppsTabState)
            assertEquals("", vm.installedAppsTabState?.query)
        } finally {
            vm.viewModelScope.cancel()
        }
    }
}
