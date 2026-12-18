/*
 * Copyright (c) 2026 慕寒_Official. All Rights Reserved.
 *
 * 本项目仅供学习与技术交流使用，使用者需自行承担一切风险与后果；
 * 作者（慕寒_Official）不对使用本模块产生的任何问题承担责任。
 * 本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联或背书关系。
 */

package com.muhan.traecustom;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 模块配置读写。Activity 与 ConfigProvider 共用。
 */
public final class ConfigStore {
    public static final String PREFS = "trae_custom_model";
    public static final String KEY_ENABLE_SHOW = "enable_show_custom_model";
    public static final String KEY_ENABLE_LOCAL = "enable_local_models";
    public static final String KEY_MODELS = "local_models";

    private ConfigStore() {
    }

    public static JSONObject defaultConfig() {
        JSONObject o = new JSONObject();
        try {
            o.put("enable_show_custom_model", true);
            o.put("enable_local_models", true);
            o.put("models", new JSONArray());
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static JSONObject load(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        JSONObject o = defaultConfig();
        try {
            o.put("enable_show_custom_model", sp.getBoolean(KEY_ENABLE_SHOW, true));
            o.put("enable_local_models", sp.getBoolean(KEY_ENABLE_LOCAL, true));
            String raw = sp.getString(KEY_MODELS, "[]");
            JSONArray arr = new JSONArray(raw);
            o.put("models", arr);
        } catch (Throwable ignored) {
        }
        return o;
    }

    public static void save(Context ctx, boolean enableShow, boolean enableLocal, JSONArray models) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit()
                .putBoolean(KEY_ENABLE_SHOW, enableShow)
                .putBoolean(KEY_ENABLE_LOCAL, enableLocal)
                .putString(KEY_MODELS, models.toString())
                .apply();
    }
}