import { onMounted, reactive, ref, watch } from 'vue'
import { getCurrentUser, login, logout } from '../api/auth'
import { getErrorMessage, isUnauthorized } from '../api/request'
import type { LoginRequest, LoginUser } from '../types/auth'

/**
 * 登录页 Composable：集中管理登录表单状态、登录态检查、登录提交和登出逻辑。
 * 组件挂载时自动调用 getCurrentUser 检查会话，根据结果决定展示登录表单还是已登录界面。
 * 所有业务异常统一收敛到 errorMessage，由视图层直接绑定展示。
 *
 * @returns 包含响应式状态（form / user / loading / checking / showPassword / errorMessage）
 *          以及方法 submit / signOut 的对象
 */
export function useLogin() {
  const form = reactive<LoginRequest>({ username: '', password: '' })
  const user = ref<LoginUser | null>(null)
  const loading = ref(false) // 登录/登出请求进行中，用于按钮禁用
  const checking = ref(true) // 挂载阶段的登录态检查，用于首屏 loading
  const showPassword = ref(false)
  const errorMessage = ref('')

  // 用户输入时清除之前的错误提示，避免残留旧错误干扰新的提交
  watch([() => form.username, () => form.password], () => {
    errorMessage.value = ''
  }, { flush: 'sync' })

  // 组件挂载后立即检查服务端登录态（Cookie 是否仍有效），以决定首屏展示
  onMounted(async () => {
    try {
      user.value = await getCurrentUser()
    } catch (error: unknown) {
      // 首次访问没有会话是正常状态，只有网络或服务异常需要提示。
      if (!isUnauthorized(error)) errorMessage.value = getErrorMessage(error)
    } finally {
      checking.value = false
    }
  })

  /**
   * 提交登录请求：依次执行防重复点击守卫、非空校验、长度校验，通过后调用后端 login 接口。
   * 登录成功将 user 设为后端返回的用户信息，失败将错误文案写入 errorMessage。
   */
  async function submit(): Promise<void> {
    if (checking.value || loading.value) return
    errorMessage.value = ''

    if (!form.username.trim() || !form.password.trim()) {
      errorMessage.value = '用户名和密码不能为空'
      return
    }

    if (form.username.length > 64 || form.password.length > 256) {
      errorMessage.value = '用户名或密码过长'
      return
    }

    loading.value = true
    try {
      user.value = await login({
        username: form.username.trim(),
        password: form.password,
      })
      form.password = ''
      showPassword.value = false
    } catch (error: unknown) {
      errorMessage.value = getErrorMessage(error)
    } finally {
      loading.value = false
    }
  }

  function clearSession(message = '') {
    user.value = null
    form.password = ''
    showPassword.value = false
    errorMessage.value = message
  }

  async function signOut(): Promise<void> {
    if (loading.value) return
    loading.value = true
    errorMessage.value = ''
    try {
      await logout()
      clearSession()
    } catch (error: unknown) {
      if (isUnauthorized(error)) clearSession()
      else errorMessage.value = getErrorMessage(error)
    } finally {
      loading.value = false
    }
  }

  return {
    form,
    user,
    loading,
    checking,
    showPassword,
    errorMessage,
    submit,
    signOut,
    clearSession,
  }
}
