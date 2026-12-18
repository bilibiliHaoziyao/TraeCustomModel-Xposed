/*
 * Copyright (c) 2026 慕寒_Official. All Rights Reserved.
 *
 * 本项目仅供学习与技术交流使用，使用者需自行承担一切风险与后果；
 * 作者（慕寒_Official）不对使用本模块产生的任何问题承担责任。
 * 本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联或背书关系。
 */

package com.muhan.traecustom;

import android.app.Application;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Bundle;

import de.robv.android.xposed.AndroidAppHelper;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

import org.json.JSONArray;
import org.json.JSONObject;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * TRAE CN 安卓端自定义模型解锁模块。
 *
 * 核心原理（来自桌面端逆向）：
 * 1) 桌面端拉取模型列表时会带 show_custom_model=true，服务端才会把账号下"自定义模型"
 *    放进 custom_models；安卓端 /api/remote/v1/models 没带这个参数，所以看不到自定义模型。
 *    这里给该请求自动补上 show_custom_model=true。
 * 2) 安卓端本身已支持解析 custom_models 并在发消息时携带 custom_model 字段
 *    （ConversationViewModel.toCreateTaskCustomModel 会深拷贝 rawModel）。
 *    为了支持手机端独立配置，模块还支持在本机注入自定义模型条目。
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "TraeCustomModel";
    private static final String TARGET_PKG = "com.bytedance.trae.cn";

    private static volatile JSONObject sCachedConfig;
    private static volatile long sCacheTime;
    private static final long CACHE_TTL_MS = 1500L;

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (!TARGET_PKG.equals(lpparam.packageName)) {
            return;
        }
        log("loaded in " + lpparam.packageName + ", process=" + lpparam.processName);
        hookModelListRequest(lpparam.classLoader);
        hookModelParse(lpparam.classLoader);
    }

    // ---------------------------------------------------------------------
    // 1. 给 /api/remote/v1/models 请求追加 show_custom_model=true
    // ---------------------------------------------------------------------
    private void hookModelListRequest(final ClassLoader cl) {
        try {
            Class<?> builderCls = XposedHelpers.findClass("com.bytedance.retrofit2.client.Request$Builder", cl);
            XposedHelpers.findAndHookMethod(builderCls, "build", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object req = param.getResult();
                        if (req == null) return;
                        if (!isShowCustomEnabled()) return;
                        Object urlObj = XposedHelpers.callMethod(req, "getUrl");
                        if (!(urlObj instanceof String)) return;
                        String url = (String) urlObj;
                        if (url == null || !url.contains("api/remote/v1/models")) return;
                        if (url.contains("show_custom_model=")) return;
                        String newUrl = url + (url.contains("?") ? "&" : "?") + "show_custom_model=true";
                        Object nb = XposedHelpers.callMethod(req, "newBuilder");
                        XposedHelpers.callMethod(nb, "url", newUrl);
                        Object newReq = XposedHelpers.callMethod(nb, "build");
                        param.setResult(newReq);
                        log("patched models url -> " + newUrl);
                    } catch (Throwable t) {
                        log("patch url failed: " + t);
                    }
                }
            });
            log("hook Request.Builder.build OK");
        } catch (Throwable t) {
            log("hook Request.Builder.build failed: " + t);
        }
    }

    // ---------------------------------------------------------------------
    // 2. 在模型列表解析结果里注入本机自定义模型
    // ---------------------------------------------------------------------
    private void hookModelParse(final ClassLoader cl) {
        try {
            Class<?> companion = XposedHelpers.findClass(
                    "com.bytedance.trae.conversation.network.IRemoteModelsApi$Companion", cl);

            XC_MethodHook parseHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object res = param.getResult();
                        if (!(res instanceof List)) return;
                        List merged = injectLocalModels(cl, (List) res);
                        if (merged != null) {
                            param.setResult(merged);
                        }
                    } catch (Throwable t) {
                        log("inject local models failed: " + t);
                    }
                }
            };
            XC_MethodHook normalizeHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Object res = param.getResult();
                        if (!(res instanceof List)) return;
                        List merged = injectLocalModels(cl, (List) res);
                        if (merged != null) {
                            param.setResult(merged);
                        }
                    } catch (Throwable t) {
                        log("inject local models failed: " + t);
                    }
                }
            };

            XposedHelpers.findAndHookMethod(companion, "parseModels", String.class, parseHook);
            XposedHelpers.findAndHookMethod(companion, "normalizeModels", List.class, normalizeHook);
            log("hook parseModels/normalizeModels OK");
        } catch (Throwable t) {
            log("hook model parse failed: " + t);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private List injectLocalModels(ClassLoader cl, List origin) {
        JSONObject cfg = getConfig();
        if (cfg == null || !cfg.optBoolean("enable_local_models", true)) {
            return null;
        }
        JSONArray models = cfg.optJSONArray("models");
        if (models == null || models.length() == 0) {
            return null;
        }

        List out = new ArrayList(origin);
        boolean changed = false;
        for (int i = 0; i < models.length(); i++) {
            JSONObject m = models.optJSONObject(i);
            if (m == null) continue;
            String modelName = safe(m.optString("model_name", ""));
            String baseUrl = safe(m.optString("base_url", ""));
            if (modelName.isEmpty() || baseUrl.isEmpty()) continue;

            String displayName = safe(m.optString("display_name", ""));
            if (displayName.isEmpty()) displayName = modelName;

            String configName = safe(m.optString("config_name", ""));
            if (configName.isEmpty()) configName = modelName;

            if (containsName(out, configName)) {
                continue;
            }

            try {
                Object item = buildRemoteModelItem(cl, m, configName, displayName, modelName, baseUrl);
                if (item != null) {
                    out.add(item);
                    changed = true;
                    log("injected local model: " + configName + " (" + modelName + ")");
                }
            } catch (Throwable t) {
                log("build local model failed: " + t);
            }
        }
        return changed ? out : null;
    }

    private boolean containsName(List list, String name) {
        for (Object o : list) {
            if (o == null) continue;
            try {
                Object n = XposedHelpers.callMethod(o, "getName");
                if (name.equals(n)) return true;
                Object id = XposedHelpers.callMethod(o, "getId");
                if (name.equals(id)) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private Object buildRemoteModelItem(ClassLoader cl, JSONObject m, String configName,
                                        String displayName, String modelName, String baseUrl) throws Exception {
        String protocol = safe(m.optString("protocol", "openai"));
        String provider = safe(m.optString("provider", ""));
        String suffix;
        if ("anthropic".equals(protocol)) {
            suffix = "/v1/messages";
            if (provider.isEmpty()) provider = "custom_anthropic_compatible";
        } else if ("responses".equals(protocol)) {
            suffix = "/responses";
            if (provider.isEmpty()) provider = "custom_responses_compatible";
        } else {
            suffix = "/chat/completions";
            if (provider.isEmpty()) provider = "custom_openai_compatible";
        }
        String resolvedUrl = resolveBaseUrl(baseUrl, suffix);
        String apiKey = safe(m.optString("api_key", ""));
        boolean multimodal = m.optBoolean("multimodal", false);
        long maxTokens = m.optLong("max_tokens", 0L);
        long promptMaxTokens = m.optLong("prompt_max_tokens", 0L);
        String customId = "local-" + Integer.toHexString((provider + "|" + modelName + "|" + resolvedUrl).hashCode());

        JSONObject raw = new JSONObject();
        raw.put("provider", provider);
        raw.put("config_name", configName);
        raw.put("config_source", 3);
        raw.put("is_preset", false);
        raw.put("name", configName);
        raw.put("display_name", displayName);
        raw.put("model_name", modelName);
        raw.put("display_model_name", displayName);
        raw.put("ak", apiKey);
        raw.put("base_url", resolvedUrl);
        raw.put("custom_model_id", customId);
        raw.put("use_remote_service", true);
        raw.put("client_connect", false);
        raw.put("multimodal", multimodal);
        raw.put("status", true);
        raw.put("is_builtin", false);
        if (maxTokens > 0) raw.put("max_tokens", maxTokens);
        if (promptMaxTokens > 0) raw.put("prompt_max_tokens", promptMaxTokens);

        // 转成目标进程里的 Gson JsonObject，避免模块与宿主 Gson 类加载器不一致
        Class<?> gsonJsonObjectCls = XposedHelpers.findClass("com.google.gson.JsonObject", cl);
        Object rawGson = toGsonJsonObject(cl, raw.toString());
        if (rawGson == null) throw new IllegalStateException("cannot convert rawModel to gson JsonObject");

        Class<?> rmiCls = XposedHelpers.findClass(
                "com.bytedance.trae.conversation.network.RemoteModelItem", cl);
        Class<?> reasoningCls = XposedHelpers.findClass(
                "com.bytedance.trae.conversation.network.ReasoningEffortConfig", cl);
        Class<?> ctxTokensCls = XposedHelpers.findClass(
                "com.bytedance.trae.conversation.network.ContextWindowTokens", cl);

        Class<?>[] types = new Class<?>[]{
                String.class, String.class, String.class, boolean.class,
                Boolean.class, Boolean.class, Integer.class, String.class,
                String.class, String.class, String.class, Boolean.class,
                String.class, gsonJsonObjectCls, boolean.class,
                reasoningCls, ctxTokensCls, boolean.class
        };
        Object[] args = new Object[]{
                "local:" + configName,      // id
                configName,                 // name
                displayName,                // displayName
                Boolean.FALSE,              // isBuiltin
                Boolean.valueOf(multimodal),// multimodal
                Boolean.FALSE,              // isPreset
                Integer.valueOf(3),         // configSource = 3 (Personal/Custom)
                provider,                   // provider
                customId,                   // customModelId
                null,                       // iconLight
                null,                       // iconDark
                null,                       // isInternalUsageLimit
                null,                       // features
                rawGson,                    // rawModel
                Boolean.FALSE,              // isDefault
                null,                       // reasoningEffortConfig
                null,                       // contextWindowTokens
                Boolean.FALSE               // maxMode
        };
        Constructor<?> ctor = XposedHelpers.findConstructorExact(rmiCls, types);
        ctor.setAccessible(true);
        return ctor.newInstance(args);
    }

    private String resolveBaseUrl(String baseUrl, String suffix) {
        String u = baseUrl.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.endsWith("/chat/completions") || u.endsWith("/v1/messages") || u.endsWith("/responses")) {
            return u;
        }
        return u + suffix;
    }

    private Object toGsonJsonObject(ClassLoader cl, String json) {
        try {
            Class<?> parserCls = XposedHelpers.findClass("com.google.gson.JsonParser", cl);
            Object el;
            try {
                Method parseString = parserCls.getMethod("parseString", String.class);
                el = parseString.invoke(null, json);
            } catch (NoSuchMethodException e) {
                Object parser = parserCls.getDeclaredConstructor().newInstance();
                Method parse = parserCls.getMethod("parse", String.class);
                el = parse.invoke(parser, json);
            }
            return XposedHelpers.callMethod(el, "getAsJsonObject");
        } catch (Throwable t) {
            log("toGsonJsonObject failed: " + t);
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // 配置读取：通过 ContentProvider 跨进程读取模块配置，带短缓存
    // ---------------------------------------------------------------------
    private boolean isShowCustomEnabled() {
        JSONObject c = getConfig();
        return c == null || c.optBoolean("enable_show_custom_model", true);
    }

    private JSONObject getConfig() {
        long now = System.currentTimeMillis();
        JSONObject cached = sCachedConfig;
        if (cached != null && now - sCacheTime < CACHE_TTL_MS) {
            return cached;
        }
        synchronized (MainHook.class) {
            now = System.currentTimeMillis();
            if (sCachedConfig != null && now - sCacheTime < CACHE_TTL_MS) {
                return sCachedConfig;
            }
            JSONObject loaded = null;
            try {
                Application app = AndroidAppHelper.currentApplication();
                if (app != null) {
                    ContentResolver cr = app.getContentResolver();
                    Bundle b = cr.call(Uri.parse("content://" + ConfigProvider.AUTHORITY),
                            ConfigProvider.METHOD_GET_CONFIG, null, null);
                    if (b != null) {
                        String s = b.getString("config");
                        if (s != null) loaded = new JSONObject(s);
                    }
                }
            } catch (Throwable t) {
                log("read config failed: " + t);
            }
            if (loaded == null) loaded = ConfigStore.defaultConfig();
            sCachedConfig = loaded;
            sCacheTime = System.currentTimeMillis();
            return loaded;
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static void log(String msg) {
        try {
            XposedBridge.log(TAG + ": " + msg);
        } catch (Throwable ignored) {
        }
    }
}