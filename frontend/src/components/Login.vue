<script setup lang="ts">
import { computed } from 'vue'
import { useLogin } from '../hooks/useLogin'
import BrandMark from './BrandMark.vue'
import Icon from './Icon.vue'
import Workspace from './Workspace.vue'

const {
  form, user, loading, checking, showPassword, errorMessage,
  submit, signOut, clearSession,
} = useLogin()

const usernameInvalid = computed(() => errorMessage.value !== '' && form.username.trim() === '')
const passwordInvalid = computed(() => errorMessage.value !== '' && form.password === '')
</script>

<template>
  <div v-if="checking" class="auth-loading" role="status" aria-live="polite">
    <div class="auth-loading-card">
      <BrandMark :size="48" />
      <p>正在打开工作台<span class="loading-dots" aria-hidden="true">…</span></p>
    </div>
  </div>

  <Workspace
    v-else-if="user"
    :user="user"
    :logging-out="loading"
    :auth-error="errorMessage"
    @logout="signOut"
    @expired="clearSession('登录已过期，请重新登录。')"
  />

  <main v-else class="login-page">
    <section class="login-brand" aria-labelledby="login-brand-heading">
      <div class="login-brand-top">
        <BrandMark :size="38" />
        <span class="brand-word">ShortLink</span>
      </div>

      <div class="login-brand-body">
        <h1 id="login-brand-heading">长链接，<br>短一点走。</h1>
        <p class="brand-desc">把要分享的地址收短，让每一次打开都有迹可循。</p>
      </div>

      <svg class="route-art" viewBox="0 0 520 214" fill="none" aria-hidden="true">
        <path d="M14 166H176C246 166 245 86 315 86H476" stroke="#77948A" stroke-width="1.5"
          stroke-linecap="round" stroke-dasharray="2 11" />
        <path class="route-line" d="M14 166H176C246 166 245 86 315 86H448" stroke="#CFE873"
          stroke-width="5" stroke-linecap="round" />
        <path class="route-arrow" d="M437 64l25 22-25 22" stroke="#CFE873" stroke-width="5"
          stroke-linecap="round" stroke-linejoin="round" />
        <circle cx="14" cy="166" r="9" fill="#102B26" stroke="#F4B38E" stroke-width="4" />
        <circle cx="476" cy="86" r="4" fill="#CFE873" />
        <g fill="#77948A" font-family="'Segoe UI', 'Microsoft YaHei UI', sans-serif" font-size="13">
          <text x="34" y="190">长地址</text>
          <text x="421" y="37">短链入口</text>
        </g>
        <path d="M166 110h78M197 96l16 14-16 14" stroke="#54756B" stroke-width="2"
          stroke-linecap="round" stroke-linejoin="round" />
      </svg>

      <p class="login-brand-foot">你的链接，你的访问账本。</p>
    </section>

    <section class="login-pane" aria-labelledby="login-heading">
      <div class="login-form-wrap">
        <h2 id="login-heading">欢迎回来</h2>
        <p class="login-lead">登录后继续管理你的短链接。</p>

        <form class="login-form" novalidate @submit.prevent="submit">
          <div class="form-field">
            <label for="login-username">用户名</label>
            <div class="input-shell" :class="{ invalid: usernameInvalid }">
              <Icon name="user" :size="19" />
              <input
                id="login-username"
                v-model="form.username"
                name="username"
                type="text"
                autocomplete="username"
                maxlength="64"
                placeholder="输入用户名"
                :aria-invalid="usernameInvalid"
              >
            </div>
          </div>

          <div class="form-field">
            <label for="login-password">密码</label>
            <div class="input-shell" :class="{ invalid: passwordInvalid }">
              <Icon name="lock" :size="19" />
              <input
                id="login-password"
                v-model="form.password"
                name="password"
                :type="showPassword ? 'text' : 'password'"
                autocomplete="current-password"
                maxlength="256"
                placeholder="输入密码"
                :aria-invalid="passwordInvalid"
              >
              <button
                class="password-toggle"
                type="button"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                :aria-pressed="showPassword"
                @click="showPassword = !showPassword"
              >
                <Icon :name="showPassword ? 'hidden' : 'eye'" :size="19" />
              </button>
            </div>
          </div>

          <div v-if="errorMessage" class="form-alert" role="alert">
            <Icon name="alert" :size="18" />
            <span>{{ errorMessage }}</span>
          </div>

          <button class="primary-button submit-button" type="submit" :disabled="loading">
            <span v-if="loading" class="spinner" aria-hidden="true"></span>
            <span>{{ loading ? '正在登录…' : '进入工作台' }}</span>
            <Icon v-if="!loading" name="arrow" :size="19" />
          </button>
        </form>

        <p class="session-note">
          <Icon name="clock" :size="15" />
          为保护链接，连续 30 分钟无操作会自动退出登录。
        </p>
      </div>
    </section>
  </main>
</template>

<style scoped>
.auth-loading {
  min-height: 100dvh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: var(--canvas);
}

.auth-loading-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 18px;
  color: var(--ink-2);
  font-size: 15px;
}

.auth-loading-card p { margin: 0; }

.loading-dots { display: inline-block; animation: blink 1.2s ease-in-out infinite; }

@keyframes blink {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.35; }
}

@keyframes draw-route {
  from { stroke-dashoffset: 700; }
  to { stroke-dashoffset: 0; }
}

@keyframes arrive-route {
  from { opacity: 0; transform: translateX(-8px); }
  to { opacity: 1; transform: translateX(0); }
}

.login-page {
  min-height: 100dvh;
  display: grid;
  grid-template-columns: minmax(0, 1.08fr) minmax(420px, 0.92fr);
  background: var(--canvas);
}

.login-brand {
  position: relative;
  isolation: isolate;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  min-height: 100dvh;
  padding: clamp(32px, 5vw, 72px) clamp(32px, 6vw, 88px) 44px;
  color: #f6f8f0;
  background: var(--pine-950);
}

.login-brand::before {
  content: "";
  position: absolute;
  z-index: -1;
  right: -120px;
  bottom: 110px;
  width: 460px;
  height: 460px;
  border: 1px solid rgb(207 232 115 / 0.13);
  border-radius: 50%;
  box-shadow: 0 0 0 62px rgb(207 232 115 / 0.035), 0 0 0 124px rgb(207 232 115 / 0.025);
}

.login-brand-top { display: flex; align-items: center; gap: 12px; }
.brand-word { font-size: 21px; font-weight: 720; letter-spacing: -0.02em; color: currentColor; }

.login-brand-body { margin-block: auto; padding-block: 54px; max-width: 590px; }
.login-brand h1 {
  margin: 0;
  font-size: clamp(46px, 5.5vw, 76px);
  font-weight: 680;
  line-height: 1.13;
  letter-spacing: -0.055em;
  color: #f7f8ee;
}

.brand-desc {
  max-width: 460px;
  margin: 26px 0 0;
  color: #b8cbc3;
  font-size: clamp(16px, 1.35vw, 19px);
  line-height: 1.7;
}

.route-art { width: min(100%, 520px); height: auto; margin-top: 20px; overflow: visible; }
.route-line { stroke-dasharray: 700; animation: draw-route 1.15s cubic-bezier(0.2, 0.75, 0.2, 1) both; }
.route-arrow { animation: arrive-route 0.45s 0.65s cubic-bezier(0.2, 0.75, 0.2, 1) both; }
.login-brand-foot { margin: 0; color: #90aaa0; font-size: 13px; }

.login-pane {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100dvh;
  padding: 48px clamp(28px, 6vw, 84px);
}

.login-form-wrap { width: min(100%, 404px); }
.login-pane h2 { margin: 0; font-size: 34px; font-weight: 690; letter-spacing: -0.035em; color: var(--ink); }
.login-lead { margin: 10px 0 34px; color: var(--ink-2); font-size: 15px; line-height: 1.7; }

.login-form { display: grid; gap: 20px; }
.form-field { display: grid; gap: 8px; }
.form-field label { font-size: 14px; font-weight: 640; color: var(--ink); }

.input-shell {
  display: flex;
  align-items: center;
  min-height: 52px;
  padding-left: 15px;
  color: #59736a;
  background: var(--paper);
  border: 1px solid #bccac1;
  border-radius: 11px;
  transition: border-color 150ms ease, box-shadow 150ms ease;
}
.input-shell:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.16); }
.input-shell.invalid { border-color: var(--danger); }
.input-shell input {
  flex: 1;
  min-width: 0;
  height: 50px;
  padding: 0 12px;
  color: var(--ink);
  font: inherit;
  font-size: 16px;
  background: transparent;
  border: 0;
  outline: none;
}
.input-shell input::placeholder { color: var(--muted); opacity: 1; }
.input-shell input:-webkit-autofill { -webkit-text-fill-color: var(--ink); box-shadow: 0 0 0 40px var(--paper) inset; }
.password-toggle {
  display: inline-grid;
  place-items: center;
  width: 48px;
  height: 50px;
  padding: 0;
  color: var(--ink-2);
  background: transparent;
  border: 0;
  border-radius: 10px;
  cursor: pointer;
}
.password-toggle:hover { color: var(--pine-900); background: var(--sage-soft); }

.form-alert {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  padding: 12px 14px;
  color: #7e231c;
  font-size: 14px;
  line-height: 1.55;
  background: #fff1ee;
  border: 1px solid #f0c3ba;
  border-radius: 10px;
}
.form-alert :deep(svg) { flex: none; margin-top: 1px; }

.submit-button { width: 100%; min-height: 52px; margin-top: 4px; font-size: 16px; }
.submit-button :deep(svg) { margin-left: auto; }
.spinner {
  width: 17px;
  height: 17px;
  border: 2px solid rgb(255 255 255 / 0.38);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

.session-note {
  display: flex;
  gap: 7px;
  align-items: flex-start;
  margin: 26px 0 0;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.65;
}
.session-note :deep(svg) { flex: none; margin-top: 1px; }

@media (max-width: 960px) {
  .login-page { display: block; }
  .login-brand {
    min-height: 0;
    padding: 24px 24px 26px;
  }
  .login-brand-body { margin-top: 20px; padding: 0; max-width: none; }
  .login-brand h1 { font-size: clamp(32px, 8vw, 48px); }
  .brand-desc { margin-top: 12px; font-size: 15px; }
  .route-art { display: none; }
  .login-brand-foot { display: none; }
  .login-pane { min-height: 0; padding: 30px 24px 44px; align-items: flex-start; }
  .login-form-wrap { max-width: 460px; }
}

@media (max-width: 480px) {
  .login-brand { padding: 16px 18px 18px; }
  .login-brand-body { margin-top: 12px; }
  .login-brand h1 { font-size: 26px; line-height: 1.18; }
  .login-brand h1 br { display: none; }
  .brand-desc { margin-top: 6px; font-size: 13px; line-height: 1.5; }
  .login-pane { padding: 18px 18px 28px; }
  .login-pane h2 { font-size: 24px; }
  .login-lead { margin: 5px 0 18px; font-size: 14px; line-height: 1.5; }
  .login-form { gap: 14px; }
  .form-field { gap: 6px; }
  .input-shell { min-height: 48px; }
  .input-shell input { height: 46px; }
  .password-toggle { width: 46px; height: 46px; }
  .submit-button { min-height: 48px; margin-top: 2px; }
  .session-note { margin-top: 16px; font-size: 12px; }
}
</style>
