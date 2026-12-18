/*
 * Copyright (c) 2026 慕寒_Official. All Rights Reserved.
 *
 * 本项目仅供学习与技术交流使用，使用者需自行承担一切风险与后果；
 * 作者（慕寒_Official）不对使用本模块产生的任何问题承担责任。
 * 本项目为非官方第三方工具，与 TRAE 及其权利人无任何关联或背书关系。
 */

package com.muhan.traecustom;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * 供被 Hook 的 TRAE 进程读取模块配置（只读）。
 */
public class ConfigProvider extends ContentProvider {
    public static final String AUTHORITY = "com.muhan.traecustom.config";
    public static final String METHOD_GET_CONFIG = "get_config";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (METHOD_GET_CONFIG.equals(method)) {
            Bundle b = new Bundle();
            b.putString("config", ConfigStore.load(getContext()).toString());
            return b;
        }
        return super.call(method, arg, extras);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}