package com.Harris.DSH.Arbiter;

import com.Harris.DSH.Arbiter.IShellCallback;

/**
 * Shizuku UserService：以 shell（uid 2000）身份执行的远程接口。
 */
interface IShellService {
    /** 执行一条 shell 命令，返回合并后的输出 */
    String exec(String cmd);

    /** 服务的 uid（2000 = shell，0 = root） */
    int getUid();

    /* ---------------- 流式会话（交互式终端用） ---------------- */

    /** 启动持久 sh 会话，输出通过 callback 推送 */
    void startStream(IShellCallback callback);

    /** 往会话 stdin 写数据 */
    void writeStdin(in byte[] data);

    /** 会话是否还活着 */
    boolean isStreamAlive();

    /** 结束会话 */
    void stopStream();
}
