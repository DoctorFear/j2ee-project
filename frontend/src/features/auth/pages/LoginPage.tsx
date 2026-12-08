import { Input } from "@/components/ui/input";
// Giao diện Đăng nhập FutaBus
import React, { useState } from "react";
import { Link, Navigate, useLocation } from "react-router-dom";
import { BusFront, User, Lock, Eye, EyeOff, ArrowRight } from "lucide-react";
import { GoogleLogin } from "@react-oauth/google";
import { useUser } from "../useUser";
import { useAuthAction } from "@/features/auth/useAuthAction";
import { useToast } from "@/components/shared/toast/toast-context.ts";
import { sessionApi } from "../session-api";
import { getLoginDestination } from "../role-home";
import { env } from "@/lib/env";
import styles from "@/features/auth/pages/LoginPage.module.css";

export default function LoginPage() {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(true);

  const toast = useToast();
  const { submitting, handleLogin } = useAuthAction(toast);
  const { user, isAuthenticated, loginSuccess } = useUser();
  const location = useLocation();
  const from = (location.state as { from?: { pathname: string; search?: string; hash?: string } } | null)?.from;
  const returnUrl = from?.pathname ? `${from.pathname}${from.search ?? ""}${from.hash ?? ""}` : undefined;

  // Giữ nguyên trang được yêu cầu, bộ lọc và vị trí trên trang sau đăng nhập.
  if (isAuthenticated && user) {
    return <Navigate to={getLoginDestination(user.role, returnUrl)} replace />;
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!username.trim()) {
      toast.error("Vui lòng nhập tên đăng nhập hoặc email.");
      return;
    }
    if (!password) {
      toast.error("Vui lòng nhập mật khẩu.");
      return;
    }
    await handleLogin({ username: username.trim(), password }, rememberMe);
  };

  const fillDemo = (u: string, p: string) => {
    setUsername(u);
    setPassword(p);
  };

  return (
    <div className={styles.authContainer}>
      <div className={styles.authCard}>
        <div className={styles.authHeader}>
          <Link to="/" className={styles.logoWrapper}>
            <div className={styles.logoIcon}>
              <BusFront size={24} />
            </div>
            <div className={styles.logoText}>
              <div className={styles.brandName}>FUTA Bus Lines</div>
              <div className={styles.brandSub}>Chất lượng là danh dự</div>
            </div>
          </Link>
          <h1 className={styles.authTitle}>Đăng nhập tài khoản</h1>
          <p className={styles.authSubtitle}>Nhập thông tin để quản lý vé và chuyến đi của bạn</p>
        </div>

        <form noValidate onSubmit={handleSubmit}>
          <div className={styles.formGroup}>
            <label className={styles.label} htmlFor="login-username">
              <span>
                Tên đăng nhập hoặc Email <span className={styles.required}>*</span>
              </span>
            </label>
            <div className={styles.inputWrapper}>
              <User size={18} className={styles.inputIcon} />
              <Input
                id="login-username"
                type="text"
                className={styles.input}
                placeholder="Nhập tên đăng nhập hoặc email..."
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                autoComplete="username"
              />
            </div>
          </div>

          <div className={styles.formGroup}>
            <label className={styles.label} htmlFor="login-password">
              <span>
                Mật khẩu <span className={styles.required}>*</span>
              </span>
            </label>
            <div className={styles.inputWrapper}>
              <Lock size={18} className={styles.inputIcon} />
              <Input
                id="login-password"
                type={showPassword ? "text" : "password"}
                className={styles.input}
                placeholder="Nhập mật khẩu..."
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                autoComplete="current-password"
              />
              <button
                type="button"
                className={styles.eyeButton}
                onClick={() => setShowPassword(!showPassword)}
                aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
              >
                {showPassword ? <EyeOff size={18} /> : <Eye size={18} />}
              </button>
            </div>
          </div>

          <div className={styles.formOptions}>
            <label className={styles.rememberMe}>
              <input type="checkbox" checked={rememberMe} onChange={(e) => setRememberMe(e.target.checked)} />
              <span>Ghi nhớ đăng nhập</span>
            </label>

            <Link to="/forgot-password" className={styles.forgotLink}>
              Quên mật khẩu?
            </Link>
          </div>

          <button type="submit" className={styles.submitBtn} disabled={submitting}>
            {submitting ? (
              <span>Đang kiểm tra...</span>
            ) : (
              <>
                <span>Đăng nhập</span>
                <ArrowRight size={18} />
              </>
            )}
          </button>
        </form>

        {env.googleClientId && (
          <>
            {/* Divider */}
            <div style={{ display: "flex", alignItems: "center", gap: "12px", margin: "20px 0" }}>
              <div style={{ flex: 1, height: "1px", background: "#e2e8f0" }} />
              <span style={{ fontSize: "12.5px", color: "#94a3b8", fontWeight: 600, whiteSpace: "nowrap" }}>
                hoặc đăng nhập bằng
              </span>
              <div style={{ flex: 1, height: "1px", background: "#e2e8f0" }} />
            </div>

            {/* Google Login */}
            <div style={{ display: "flex", justifyContent: "center" }}>
              <GoogleLogin
                onSuccess={async (credentialResponse) => {
                  if (!credentialResponse.credential) return;
                  try {
                    const data = await sessionApi.googleLogin({
                      idToken: credentialResponse.credential,
                    });
                    loginSuccess(data, rememberMe);
                  } catch (err) {
                    const msg = err instanceof Error ? err.message : "Đăng nhập Google thất bại.";
                    toast.error(msg);
                  }
                }}
                onError={() => toast.error("Đăng nhập Google bị từ chối.")}
                useOneTap={false}
                width="100%"
                text="signin_with"
                shape="rectangular"
              />
            </div>
          </>
        )}

        {import.meta.env.DEV && (
          <div className={styles.demoBox}>
            <div className={styles.demoTitle}>
              <span>⚡ Tài khoản thử nghiệm nhanh (3 vai trò):</span>
            </div>
            <div className={styles.demoItem}>
              <span>Quản trị (Admin):</span>
              <button
                type="button"
                className={styles.demoBadge}
                onClick={() => fillDemo("admin", "Admin@123")}
                title="Bấm để điền nhanh"
              >
                admin / Admin@123
              </button>
            </div>
            <div className={styles.demoItem} style={{ marginTop: "6px" }}>
              <span>Thành viên (Member):</span>
              <button
                type="button"
                className={styles.demoBadge}
                onClick={() => fillDemo("member1", "Member@123")}
                title="Bấm để điền nhanh"
              >
                member1 / Member@123
              </button>
            </div>
            <div className={styles.demoItem} style={{ marginTop: "6px" }}>
              <span>Tài xế (Driver):</span>
              <button
                type="button"
                className={styles.demoBadge}
                onClick={() => fillDemo("driver1", "Driver@123")}
                title="Bấm để điền nhanh"
              >
                driver1 / Driver@123
              </button>
            </div>
          </div>
        )}

        <div className={styles.footerText}>
          Chưa có tài khoản FutaBus?
          <Link to="/register" className={styles.footerLink}>
            Đăng ký ngay
          </Link>
        </div>
      </div>
    </div>
  );
}
