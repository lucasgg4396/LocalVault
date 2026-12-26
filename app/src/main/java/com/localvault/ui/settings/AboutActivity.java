package com.localvault.ui.settings;

import android.os.Bundle;
import android.widget.TextView;

import com.localvault.BuildConfig;
import com.localvault.R;
import com.localvault.ui.BaseActivity;

/** 关于：独立二级页面，展示版本与产品说明。 */
public class AboutActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_about);
        setTitle(R.string.about);
        TextView version = findViewById(R.id.about_version);
        version.setText(getString(R.string.version_format, BuildConfig.VERSION_NAME));
    }
}