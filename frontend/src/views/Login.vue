<template>
  <main class="login-page">
    <section class="card" aria-labelledby="page-title">
      <h1 id="page-title">ShortLink</h1>

      <p v-if="checking" role="status">正在确认登录状态</p>

      <div v-else-if="user">
        <h2>登录成功</h2>
        <p>你好，{{ user.nickname || user.username }}</p>
        <p>账号：{{ user.username }}</p>
        <button type="button" :disabled="loading" @click="signOut">
          {{ loading ? "正在退出..." : "退出登录" }}
        </button>
      </div>

      <form v-else :aria-busy="loading" @submit.prevent="submit">
        <p class="subtitle">登录以管理短链接</p>

        <div class="field">
          <label for="username">用户名</label>
          <input
            id="username"
            v-model.trim="form.username"
            name="username"
            type="text"
            autocomplete="username"
            placeholder="请输入用户名"
            maxlength="64"
            :disabled="loading"
            required
          />
        </div>

        <div class="field">
          <label for="password">密码</label>
          <div class="password-row">
            <input
              id="password"
              v-model="form.password"
              name="password"
              :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password"
              placeholder="请输入密码"
              maxlength="256"
              :disabled="loading"
              required
            />
            <button
              class="secondary"
              type="button"
              :aria-pressed="showPassword"
              :disabled="loading"
              @click="showPassword = !showPassword"
            >
              {{ showPassword ? "隐藏" : "显示" }}
            </button>
          </div>
        </div>

        <button class="submit-button" type="submit" :disabled="!canSubmit">
          {{ loading ? "正在登录..." : "登录" }}
        </button>
      </form>

      <p v-if="errorMessage" class="message error" role="alert">
        {{ errorMessage }}
      </p>
    </section>
  </main>
</template>

<script setup lang="ts">
import { useLogin } from "../hooks/useLogin";

const {
  form,
  user,
  loading,
  checking,
  showPassword,
  errorMessage,
  canSubmit,
  submit,
  signOut,
} = useLogin();
</script>

<style scoped>
.login-page {
  display: flex;
  min-height: 100svh;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background: #f3f4f6;
}

.card {
  width: 100%;
  max-width: 420px;
  padding: 28px;
  border-radius: 16px;
  background: white;
  box-shadow: 0 8px 30px rgb(0 0 0 / 8%);
}

h1 {
  margin: 0 0 12px;
  font-size: 28px;
}

h2 {
  font-size: 20px;
}

.subtitle {
  margin: 0 0 20px;
  color: #6b7280;
}

form,
.field {
  display: flex;
  flex-direction: column;
}

form {
  gap: 18px;
}

.field {
  gap: 8px;
}

input {
  width: 100%;
  min-width: 0;
  padding: 10px 12px;
  border: 1px solid #d1d5db;
  border-radius: 8px;
  background: white;
  color: #111827;
}

.password-row {
  display: flex;
  gap: 8px;
}

.password-row input {
  flex: 1;
}

button {
  padding: 10px 14px;
  border: 0;
  border-radius: 8px;
  color: white;
  background: #2563eb;
  cursor: pointer;
  white-space: nowrap;
}

.secondary {
  color: #374151;
  background: #e5e7eb;
}

button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

input:focus-visible,
button:focus-visible {
  outline: 2px solid #2563eb;
  outline-offset: 2px;
}

.message {
  margin-top: 18px;
  overflow-wrap: anywhere;
}

.error {
  color: #b91c1c;
}

@media (max-width: 480px) {
  .login-page {
    padding: 16px;
  }

  .card {
    padding: 20px;
  }
}
</style>
