package com.localvault.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;

import android.content.Context;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.localvault.R;
import com.localvault.VaultApp;
import com.localvault.database.VaultDatabase;
import com.localvault.ui.importexport.ImportExportActivity;
import com.localvault.ui.settings.ExportPolicyActivity;
import com.localvault.ui.settings.SettingsActivity;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 验证其余页面能正常加载（布局 inflate 与基础渲染）。 */
@RunWith(AndroidJUnit4.class)
public class LayoutSmokeTest {

    private Context context;

    @Before
    public void setUp() throws Exception {
        context = ApplicationProvider.getApplicationContext();
        VaultApp.get().repository().lock();
        context.deleteDatabase(VaultDatabase.DB_NAME);
        VaultApp.get().repository().createVault("master-password".toCharArray());
    }

    @After
    public void tearDown() {
        VaultApp.get().repository().lock();
        context.deleteDatabase(VaultDatabase.DB_NAME);
    }

    @Test
    public void settingsPageLoads() {
        ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class);
        onView(withId(R.id.settings_container)).check(matches(isDisplayed()));
        scenario.close();
    }

    @Test
    public void exportPolicyPageLoads() {
        ActivityScenario<ExportPolicyActivity> scenario = ActivityScenario.launch(ExportPolicyActivity.class);
        onView(withId(R.id.policy_list)).check(matches(isDisplayed()));
        scenario.close();
    }

    @Test
    public void importExportPageLoads() {
        ActivityScenario<ImportExportActivity> scenario = ActivityScenario.launch(ImportExportActivity.class);
        onView(withId(R.id.export_txt_button)).check(matches(isDisplayed()));
        onView(withId(R.id.import_button)).check(matches(isDisplayed()));
        scenario.close();
    }
}
