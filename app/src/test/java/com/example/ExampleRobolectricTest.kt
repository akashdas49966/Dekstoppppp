package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.akash.desktopbrowser.data.ProjectExportRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Akash Desktop Browser", appName)
  }

  @Test
  fun `validate bundled project zip contains complete Android Studio project`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = ProjectExportRepository(context)
    val index = repo.loadProjectFileIndex().getOrThrow()
    assertTrue("Expected bundled ZIP to index project files", index.isNotEmpty())

    val report = repo.validateProject()
    assertTrue("Expected ZIP integrity check to pass", report.zipIntegrityOk)
    assertTrue("Missing files: ${report.missingFiles}", report.missingFiles.isEmpty())
    assertEquals(0, report.excludedTempCount)
    assertTrue("Unexpected validation errors: ${report.errors}", report.errors.isEmpty())
  }
}
