import { useState } from "react";
import { Button, Card, Input, Space, Typography } from "antd";
import { login, register } from "../apis/api";

export default function Login({ onLogin }: { onLogin: () => void }) {
  const [mode, setMode] = useState<"login" | "register">("login");
  const [username, setUsername] = useState("admin");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  const isRegister = mode === "register";

  const submit = async () => {
    setLoading(true);
    setError("");
    try {
      if (isRegister) {
        await register(username.trim(), password);
      } else {
        await login(username.trim(), password);
      }
      onLogin();
    } catch (e) {
      // 409/400 的细节在响应体里，这里给个不误导的通用文案
      setError(isRegister ? "注册失败：用户名可能已存在，或密码不足 6 位" : "用户名或密码错误");
    } finally {
      setLoading(false);
    }
  };

  return (
    <div
      style={{
        minHeight: "100vh",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        background: "#0f1115",
      }}
    >
      <Card title={isRegister ? "注册 TracePilot 账号" : "TracePilot 控制台登录"} style={{ width: 360 }}>
        <Space direction="vertical" style={{ width: "100%" }} size="middle">
          <Input
            placeholder="用户名（至少 2 个字符）"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
          />
          <Input.Password
            placeholder={isRegister ? "密码（至少 6 位）" : "密码"}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            onPressEnter={submit}
          />
          {error && <Typography.Text type="danger">{error}</Typography.Text>}
          <Button type="primary" block loading={loading} onClick={submit}>
            {isRegister ? "注册并进入" : "登录"}
          </Button>
          <Typography.Link
            onClick={() => {
              setMode(isRegister ? "login" : "register");
              setError("");
            }}
          >
            {isRegister ? "已有账号？去登录" : "没有账号？去注册"}
          </Typography.Link>
          {!isRegister && (
            <Typography.Text type="secondary">
              开发种子账号：admin / admin123
            </Typography.Text>
          )}
        </Space>
      </Card>
    </div>
  );
}
