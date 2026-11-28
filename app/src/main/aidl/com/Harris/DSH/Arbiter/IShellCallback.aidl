package com.Harris.DSH.Arbiter;

/**
 * 流式 shell 的输出回调（UserService → App）。
 */
interface IShellCallback {
    /** 进程输出（原始字节，保留 ANSI 转义序列） */
    void onOutput(in byte[] data);

    /** 进程退出（code = -1 表示异常终止） */
    void onExit(int code);
}
