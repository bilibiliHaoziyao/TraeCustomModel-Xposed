/*
 * Copyright (c) 2026 慕寒_Official. All Rights Reserved.
 *
 * 本项目仅供学习与技术交流使用，使用者需自行承担一切风险与后果；
 * 作者（慕寒_Official）不对使用本模块产生的任何问题承担责任。
 * 本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联或背书关系。
 */

package com.muhan.traecustom;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 模块配置界面（纯原生控件，无第三方依赖）。
 */
public class MainActivity extends Activity {

    private CheckBox cbShow;
    private CheckBox cbLocal;
    private CheckBox cbMultimodal;
    private LinearLayout modelContainer;
    private EditText etDisplayName;
    private EditText etConfigName;
    private EditText etModelName;
    private EditText etProvider;
    private EditText etBaseUrl;
    private EditText etApiKey;
    private EditText etMaxTokens;
    private EditText etPromptMaxTokens;
    private Spinner spProtocol;

    private JSONArray models = new JSONArray();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("TRAE 自定义模型 v2.0");

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, dp(32));
        sv.addView(root);

        root.addView(header("使用说明"));
        root.addView(body(
                "1. 先在电脑端 TRAE 的「设置 → 模型 → 添加模型」里配置好自定义模型（填写 Base URL / API Key / 模型 ID）。\n" +
                "2. 在 LSPosed 中启用本模块，作用域勾选 TRAE（com.bytedance.trae.cn），然后强制停止并重新打开 TRAE。\n" +
                "3. 打开 TRAE 手机端「模型选择」弹窗，点刷新，即可在「自定义模型」分组看到电脑端配置的模型。\n\n" +
                "原理：桌面端拉取模型列表时会携带 show_custom_model=true，而安卓端没带。本模块会给安卓端的 /api/remote/v1/models 请求自动补上该参数，服务端就会返回账号下的 custom_models；安卓端本身已有完整的 custom_model 解析与发送逻辑，无需其他改动。\n" +
                "注意：电脑端添加模型时，Base URL 必须是手机也能访问的公网/局域网地址；使用 Ollama 等仅本机可访问的地址时，手机端无法直连（除非填电脑的局域网 IP）。"));

        root.addView(space(12));
        cbShow = new CheckBox(this);
        cbShow.setText("同步电脑端自定义模型（给模型列表请求加 show_custom_model=true）");
        cbShow.setTextSize(15);
        root.addView(cbShow);

        cbLocal = new CheckBox(this);
        cbLocal.setText("启用本机注入模型（实验性，下面的自定义模型会直接注入模型列表）");
        cbLocal.setTextSize(15);
        root.addView(cbLocal);

        Button saveSwitch = new Button(this);
        saveSwitch.setText("保存开关设置");
        saveSwitch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                persist();
                toast("已保存，重启 TRAE 生效");
            }
        });
        root.addView(saveSwitch);

        root.addView(divider());
        root.addView(header("本机自定义模型（实验性）"));
        root.addView(body(
                "如果你不方便在电脑端配置，也可以在这里直接添加。此处添加的模型会以「本地注入」的方式出现在模型列表的「自定义模型」分组中，并由 TRAE 云端按 OpenAI / Anthropic / Responses 协议代为请求你填写的 Base URL。\n" +
                "若服务端校验模型是否已注册导致发送失败，请改用电脑端添加方式（上方开关）。"));

        modelContainer = new LinearLayout(this);
        modelContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(modelContainer);

        root.addView(space(8));
        root.addView(label("显示名称（可选）"));
        etDisplayName = edit("例如：我的 DeepSeek", InputType.TYPE_CLASS_TEXT);
        root.addView(etDisplayName);

        root.addView(label("配置名（可选，默认用模型 ID）"));
        etConfigName = edit("例如：my-deepseek", InputType.TYPE_CLASS_TEXT);
        root.addView(etConfigName);

        root.addView(label("模型 ID（必填）"));
        etModelName = edit("例如：deepseek-chat / gpt-4o-mini", InputType.TYPE_CLASS_TEXT);
        root.addView(etModelName);

        root.addView(label("接口协议"));
        spProtocol = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[]{"OpenAI 兼容 (/chat/completions)", "Anthropic 兼容 (/v1/messages)", "OpenAI Responses (/responses)"});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spProtocol.setAdapter(adapter);
        root.addView(spProtocol);

        root.addView(label("Base URL（必填，可填到域名，也可填完整接口地址）"));
        etBaseUrl = edit("例如：https://api.deepseek.com", InputType.TYPE_TEXT_VARIATION_URI | InputType.TYPE_CLASS_TEXT);
        root.addView(etBaseUrl);

        root.addView(label("服务商 ID（可选，留空按协议自动）"));
        etProvider = edit("留空；或填 openai / deepseek / anthropic 等", InputType.TYPE_CLASS_TEXT);
        root.addView(etProvider);

        root.addView(label("API Key（ak）"));
        etApiKey = edit("sk-...", InputType.TYPE_TEXT_VARIATION_PASSWORD | InputType.TYPE_CLASS_TEXT);
        root.addView(etApiKey);

        cbMultimodal = new CheckBox(this);
        cbMultimodal.setText("支持图片输入（multimodal）");
        root.addView(cbMultimodal);

        root.addView(label("最大输出 tokens（可选）"));
        etMaxTokens = edit("留空或 0 表示不指定", InputType.TYPE_CLASS_NUMBER);
        root.addView(etMaxTokens);

        root.addView(label("最大上下文 tokens（可选）"));
        etPromptMaxTokens = edit("留空或 0 表示不指定", InputType.TYPE_CLASS_NUMBER);
        root.addView(etPromptMaxTokens);

        Button addBtn = new Button(this);
        addBtn.setText("添加本机模型");
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addModel();
            }
        });
        root.addView(addBtn);

        root.addView(divider());
        root.addView(body("提示：修改后请强制停止 TRAE 并重新打开；模型列表弹窗下拉刷新即可。日志可在 LSPosed 日志中过滤 TraeCustomModel 查看。"));

        root.addView(divider());
        TextView about = body(
                "TRAE 自定义模型 Xposed 模块 v2.0.0\n\n" +
                "版权信息：Copyright © 2026 慕寒_Official 版权所有。\n\n" +
                "免责声明：本软件仅供学习交流使用，请勿用于商业用途或任何违反相关服务条款、法律法规的场景；" +
                "使用本模块产生的一切风险与后果（包括但不限于账号限制、数据异常、服务中断）均由使用者自行承担，" +
                "作者（慕寒_Official）不承担任何责任。\n\n" +
                "本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联、授权或背书关系；" +
                "TRAE 及相关商标、接口与服务的权利归原权利人所有。");
        root.addView(about);

        setContentView(sv);
        loadConfig();
    }

    private void loadConfig() {
        JSONObject cfg = ConfigStore.load(this);
        cbShow.setChecked(cfg.optBoolean("enable_show_custom_model", true));
        cbLocal.setChecked(cfg.optBoolean("enable_local_models", true));
        JSONArray arr = cfg.optJSONArray("models");
        models = arr == null ? new JSONArray() : arr;
        renderModels();
    }

    private void persist() {
        ConfigStore.save(this, cbShow.isChecked(), cbLocal.isChecked(), models);
    }

    private void addModel() {
        String modelName = etModelName.getText().toString().trim();
        String baseUrl = etBaseUrl.getText().toString().trim();
        if (modelName.isEmpty() || baseUrl.isEmpty()) {
            toast("模型 ID 和 Base URL 必填");
            return;
        }
        try {
            JSONObject m = new JSONObject();
            String display = etDisplayName.getText().toString().trim();
            String configName = etConfigName.getText().toString().trim();
            if (configName.isEmpty()) configName = modelName;
            m.put("display_name", display.isEmpty() ? modelName : display);
            m.put("config_name", configName);
            m.put("model_name", modelName);
            m.put("protocol", protocolKey(spProtocol.getSelectedItemPosition()));
            m.put("base_url", baseUrl);
            m.put("provider", etProvider.getText().toString().trim());
            m.put("api_key", etApiKey.getText().toString().trim());
            m.put("multimodal", cbMultimodal.isChecked());
            m.put("max_tokens", parseLong(etMaxTokens.getText().toString()));
            m.put("prompt_max_tokens", parseLong(etPromptMaxTokens.getText().toString()));

            // 去重：同配置名覆盖
            JSONArray next = new JSONArray();
            for (int i = 0; i < models.length(); i++) {
                JSONObject old = models.optJSONObject(i);
                if (old != null && configName.equals(old.optString("config_name"))) continue;
                next.put(old);
            }
            next.put(m);
            models = next;
            persist();
            renderModels();
            etDisplayName.setText("");
            etConfigName.setText("");
            etModelName.setText("");
            etBaseUrl.setText("");
            etProvider.setText("");
            etApiKey.setText("");
            etMaxTokens.setText("");
            etPromptMaxTokens.setText("");
            cbMultimodal.setChecked(false);
            toast("已添加。请强制停止 TRAE 后重新打开");
        } catch (Throwable t) {
            toast("保存失败: " + t);
        }
    }

    private void renderModels() {
        modelContainer.removeAllViews();
        if (models.length() == 0) {
            TextView tv = body("（暂无本机模型）");
            modelContainer.addView(tv);
            return;
        }
        for (int i = 0; i < models.length(); i++) {
            final int index = i;
            final JSONObject m = models.optJSONObject(i);
            if (m == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(4), 0, dp(4));
            TextView tv = new TextView(this);
            tv.setTextSize(13);
            tv.setText(m.optString("display_name") + "\n" + m.optString("model_name") + " · " + m.optString("protocol")
                    + "\n" + m.optString("base_url"));
            tv.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(tv);
            Button del = new Button(this);
            del.setText("删除");
            del.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    JSONArray next = new JSONArray();
                    for (int j = 0; j < models.length(); j++) {
                        if (j != index) next.put(models.opt(j));
                    }
                    models = next;
                    persist();
                    renderModels();
                }
            });
            row.addView(del);
            modelContainer.addView(row);
        }
    }

    private static String protocolKey(int pos) {
        if (pos == 1) return "anthropic";
        if (pos == 2) return "responses";
        return "openai";
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable t) {
            return 0L;
        }
    }

    private TextView header(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(17);
        tv.setGravity(Gravity.START);
        tv.setPadding(0, dp(4), 0, dp(4));
        return tv;
    }

    private TextView label(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(13);
        tv.setPadding(0, dp(8), 0, dp(2));
        return tv;
    }

    private TextView body(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(13);
        tv.setLineSpacing(0, 1.2f);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        return tv;
    }

    private EditText edit(String hint, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setTextSize(14);
        et.setSingleLine(true);
        et.setInputType(inputType);
        return et;
    }

    private View space(int dpVal) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(dpVal)));
        return v;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFFDDDDDD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(12);
        v.setLayoutParams(lp);
        return v;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}