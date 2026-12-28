# 正式版编号和发布
正式版只显示三段版本号。从 5.6.1 开始，补丁位 0–9，9 后次版本加一、补丁归零（5.6.9 → 5.7.0）。测试构建不消耗正式版本号。
在 theme-999-test.yml 更新 stable，使用匹配的 release/X.Y.Z 分支构建 R8 正式包，其他开发分支保留 X.Y.Z.内部编号-theme。
内部 versionCode 继续使用 1000 + 工作流运行编号。核对包名、签名、版本和产物摘要后，发布 vX.Y.Z，附件保留 Toolbox-theme-内部编号.apk 供已有客户端拼接直链。确认可下载再更新 updates-stable 分支的 updates/stable.json，保留历史记录。
