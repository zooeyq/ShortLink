<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import type { LoginUser } from '../types/auth'
import AnalyticsView from './AnalyticsView.vue'
import BrandMark from './BrandMark.vue'
import GroupsView from './GroupsView.vue'
import Icon from './Icon.vue'
import LinksView from './LinksView.vue'
import RecycleBinView from './RecycleBinView.vue'

type ViewName = 'links' | 'groups' | 'recycle' | 'analytics'

const props = defineProps<{
  user: LoginUser
  loggingOut?: boolean
  authError?: string
}>()

const emit = defineEmits<{ logout: []; expired: [] }>()

function viewFromHash(): ViewName {
  const path = window.location.hash.replace(/^#\/?/, '').split('?')[0]
  return path === 'analytics' || path === 'groups' || path === 'recycle' ? path : 'links'
}

const view = ref<ViewName>(viewFromHash())
const selectedAnalyticsId = ref<number | null>(null)
const linkGroupFilter = ref<number | null>(null)
const mainRef = ref<HTMLElement | null>(null)

const displayName = computed(() => props.user.nickname?.trim() || props.user.username)
const initial = computed(() => Array.from(displayName.value)[0]?.toUpperCase() || 'S')

function syncFromHash() {
  const next = viewFromHash()
  if (next !== view.value) {
    view.value = next
    linkGroupFilter.value = null
  }
}

function navigate(next: ViewName, preserveGroupFilter = false) {
  view.value = next
  if (!preserveGroupFilter) linkGroupFilter.value = null
  if (window.location.hash !== `#/${next}`) {
    window.history.pushState(null, '', `#/${next}`)
  }
  window.scrollTo({ top: 0, behavior: 'auto' })
  void nextTick(() => mainRef.value?.focus({ preventScroll: true }))
}

function openGroupLinks(groupId: number) {
  linkGroupFilter.value = groupId
  navigate('links', true)
}

function openAnalytics(id: number | null) {
  selectedAnalyticsId.value = id
  navigate('analytics')
}

onMounted(() => window.addEventListener('hashchange', syncFromHash))
onUnmounted(() => window.removeEventListener('hashchange', syncFromHash))
</script>

<template>
  <div class="app-shell">
    <aside class="rail" aria-label="工作台导航">
      <div class="rail-brand">
        <BrandMark :size="36" />
        <span class="rail-word">ShortLink</span>
      </div>

      <nav class="rail-nav" aria-label="主要导航">
        <button
          class="nav-item"
          :class="{ active: view === 'links' }"
          type="button"
          :aria-current="view === 'links' ? 'page' : undefined"
          @click="navigate('links')"
        >
          <Icon name="link" :size="20" />
          <span>短链接</span>
        </button>
        <button
          class="nav-item"
          :class="{ active: view === 'groups' }"
          type="button"
          :aria-current="view === 'groups' ? 'page' : undefined"
          @click="navigate('groups')"
        >
          <Icon name="folder" :size="20" />
          <span>分组</span>
        </button>
        <button
          class="nav-item"
          :class="{ active: view === 'recycle' }"
          type="button"
          :aria-current="view === 'recycle' ? 'page' : undefined"
          @click="navigate('recycle')"
        >
          <Icon name="trash" :size="20" />
          <span>回收站</span>
        </button>
        <button
          class="nav-item"
          :class="{ active: view === 'analytics' }"
          type="button"
          :aria-current="view === 'analytics' ? 'page' : undefined"
          @click="openAnalytics(null)"
        >
          <Icon name="analytics" :size="20" />
          <span>访问分析</span>
        </button>
      </nav>

      <div class="rail-foot">
        <div class="rail-user">
          <span class="avatar" aria-hidden="true">{{ initial }}</span>
          <div class="rail-user-text">
            <strong>{{ displayName }}</strong>
            <span>@{{ user.username }}</span>
          </div>
        </div>
        <button class="rail-logout" type="button" :disabled="loggingOut" @click="emit('logout')">
          <span v-if="loggingOut" class="spinner spinner-small" aria-hidden="true"></span>
          <Icon v-else name="logout" :size="18" />
          <span>{{ loggingOut ? '正在退出…' : '退出登录' }}</span>
        </button>
      </div>
    </aside>

    <header class="mobile-bar">
      <div class="mobile-brand">
        <BrandMark :size="30" />
        <span>ShortLink</span>
      </div>
      <button
        class="mobile-logout"
        type="button"
        :disabled="loggingOut"
        :aria-label="loggingOut ? '正在退出登录' : '退出登录'"
        @click="emit('logout')"
      >
        <span v-if="loggingOut" class="spinner spinner-small-dark" aria-hidden="true"></span>
        <Icon v-else name="logout" :size="19" />
        <span>退出</span>
      </button>
    </header>

    <div class="workspace-stage">
      <div v-if="authError" class="workspace-alert" role="alert">
        <Icon name="alert" :size="19" />
        <span>{{ authError }}</span>
      </div>

      <main ref="mainRef" class="workspace-main" tabindex="-1">
        <LinksView
          v-if="view === 'links'"
          :initial-group-id="linkGroupFilter"
          @analytics="openAnalytics"
          @expired="emit('expired')"
        />
        <GroupsView
          v-else-if="view === 'groups'"
          @view-links="openGroupLinks"
          @expired="emit('expired')"
        />
        <RecycleBinView
          v-else-if="view === 'recycle'"
          @go-links="navigate('links')"
          @expired="emit('expired')"
        />
        <AnalyticsView
          v-else
          :selected-link-id="selectedAnalyticsId"
          @select-link="selectedAnalyticsId = $event"
          @go-links="navigate('links')"
          @expired="emit('expired')"
        />
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell { min-height: 100dvh; background: var(--canvas); }

.rail {
  position: fixed;
  inset: 0 auto 0 0;
  z-index: 30;
  display: flex;
  flex-direction: column;
  width: 242px;
  padding: 28px 18px 22px;
  color: #f5f8ef;
  background: var(--pine-950);
}

.rail-brand { display: flex; align-items: center; gap: 11px; padding: 0 10px; }
.rail-word { font-size: 21px; font-weight: 720; letter-spacing: -0.025em; }

.rail-nav { display: grid; gap: 6px; margin-top: 38px; }
.nav-item {
  display: flex;
  align-items: center;
  gap: 12px;
  width: 100%;
  min-height: 46px;
  padding: 0 14px;
  color: #b6cbc1;
  font: inherit;
  font-size: 15px;
  font-weight: 560;
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: 11px;
  cursor: pointer;
  transition: color 150ms ease, background-color 150ms ease;
}
.nav-item:hover { color: #f6f9f1; background: rgb(255 255 255 / 0.065); }
.nav-item.active { color: var(--pine-950); font-weight: 660; background: var(--lime); }
.nav-item:focus-visible { outline: 3px solid var(--lime-bright); outline-offset: 2px; }

.rail-foot { display: grid; gap: 14px; margin-top: auto; padding-top: 22px; border-top: 1px solid rgb(255 255 255 / 0.1); }
.rail-user { display: flex; align-items: center; gap: 10px; min-width: 0; padding: 0 6px; }
.avatar {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 36px;
  height: 36px;
  color: var(--pine-950);
  font-size: 15px;
  font-weight: 720;
  background: var(--lime);
  border-radius: 50%;
}
.rail-user-text { display: grid; gap: 2px; min-width: 0; }
.rail-user-text strong { overflow: hidden; color: #f6f8ef; font-size: 14px; font-weight: 620; text-overflow: ellipsis; white-space: nowrap; }
.rail-user-text span { overflow: hidden; color: #9cb5ab; font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.rail-logout {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 9px;
  width: 100%;
  min-height: 40px;
  padding: 0 12px;
  color: #b6cbc1;
  font: inherit;
  font-size: 13px;
  background: transparent;
  border: 0;
  border-radius: 9px;
  cursor: pointer;
}
.rail-logout:hover:not(:disabled) { color: #f8faee; background: rgb(255 255 255 / 0.06); }
.rail-logout:disabled { cursor: wait; opacity: 0.7; }
.rail-logout:focus-visible { outline: 3px solid var(--lime-bright); outline-offset: 1px; }

.workspace-stage { min-width: 0; min-height: 100dvh; margin-left: 242px; display: flex; flex-direction: column; }
.workspace-main { flex: 1; min-width: 0; width: 100%; max-width: 1400px; margin-inline: auto; padding: 36px clamp(24px, 4.4vw, 64px) 56px; outline: none; }
.workspace-alert { display: flex; align-items: flex-start; gap: 10px; margin: 24px clamp(24px, 4.4vw, 64px) -8px; padding: 12px 14px; color: #7e231c; font-size: 14px; line-height: 1.5; background: #fff1ee; border: 1px solid #f0c3ba; border-radius: 10px; }
.workspace-alert :deep(svg) { flex: none; margin-top: 1px; }
.mobile-bar { display: none; }

.spinner-small { width: 16px; height: 16px; border-width: 2px; }
.spinner-small-dark { width: 16px; height: 16px; border-color: rgb(16 43 38 / 0.22); border-top-color: var(--pine-900); animation: spin 0.8s linear infinite; border-radius: 50%; }

@media (max-width: 900px) {
  .rail {
    inset: auto 0 0 0;
    width: auto;
    height: calc(66px + env(safe-area-inset-bottom));
    padding: 7px 14px max(7px, env(safe-area-inset-bottom));
    box-shadow: 0 -12px 30px rgb(10 30 25 / 0.14);
  }
  .rail-brand, .rail-foot { display: none; }
  .rail-nav { display: flex; gap: 4px; margin: 0; height: 100%; }
  .nav-item {
    flex: 1;
    flex-direction: column;
    justify-content: center;
    gap: 3px;
    min-width: 0;
    min-height: 50px;
    padding: 2px 3px;
    font-size: 12px;
    line-height: 1.25;
    border-radius: 12px;
  }
  .nav-item :deep(svg) { width: 19px; height: 19px; }
  .nav-item:hover { background: transparent; }
  .nav-item.active { color: var(--pine-950); background: var(--lime); }
  .mobile-bar {
    position: sticky;
    top: 0;
    z-index: 25;
    display: flex;
    align-items: center;
    justify-content: space-between;
    height: 60px;
    padding: 0 20px;
    color: var(--pine-950);
    background: var(--canvas);
    border-bottom: 1px solid var(--line-soft);
  }
  .mobile-brand { display: flex; align-items: center; gap: 9px; font-size: 18px; font-weight: 720; letter-spacing: -0.025em; }
  .mobile-logout { display: inline-flex; align-items: center; gap: 6px; min-height: 44px; padding: 0 10px; color: var(--ink-2); font: inherit; font-size: 13px; background: transparent; border: 0; border-radius: 8px; cursor: pointer; }
  .mobile-logout:hover:not(:disabled) { background: var(--sage-soft); }
  .mobile-logout:disabled { opacity: 0.65; cursor: wait; }
  .workspace-stage { margin-left: 0; padding-bottom: calc(78px + env(safe-area-inset-bottom)); }
  .workspace-main { padding: 26px 24px 38px; }
  .workspace-alert { margin: 18px 24px 0; }
}

@media (max-width: 560px) {
  .workspace-main { padding: 23px 17px 36px; }
  .workspace-alert { margin: 16px 17px 0; }
  .mobile-bar { padding: 0 17px; }
}
</style>
