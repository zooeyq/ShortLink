<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { isWebUrl } from '../api/links'
import type { CreateLinkRequest, LinkGroup } from '../types/link'
import { toLocalApiDateTime } from '../utils/link-format'
import Icon from './Icon.vue'

const props = defineProps<{
  groups: LinkGroup[]
  defaultGroupId: number | null
  busy: boolean
  error: string
}>()
const emit = defineEmits<{ close: []; submit: [items: CreateLinkRequest[]] }>()

const dialog = ref<HTMLDialogElement | null>(null)
const text = ref('')
const groupId = ref<number | null>(props.defaultGroupId)
const expiresAt = ref('')
const localError = ref('')
const urlInput = ref<HTMLTextAreaElement | null>(null)

const lines = computed(() => text.value.split(/\r?\n/).map(line => line.trim()).filter(Boolean))
const selectedGroupTitle = computed(() => {
  if (groupId.value === null) return '未分组'
  return props.groups.find(group => group.id === groupId.value)?.name ?? '未分组'
})

function close() {
  if (!props.busy) {
    if (dialog.value?.open) dialog.value.close()
    else emit('close')
  }
}

function submit() {
  localError.value = ''
  if (!lines.value.length) {
    localError.value = '请至少输入一个原网址，每行一个'
    urlInput.value?.focus()
    return
  }
  if (lines.value.length > 100) {
    localError.value = `单次最多生成 100 条，目前输入了 ${lines.value.length} 条`
    return
  }
  const invalidIndex = lines.value.findIndex(line => !isWebUrl(line))
  if (invalidIndex !== -1) {
    localError.value = `第 ${invalidIndex + 1} 个地址无效，请确保以 http:// 或 https:// 开头`
    return
  }
  if (expiresAt.value && !(Date.parse(expiresAt.value) > Date.now())) {
    localError.value = '到期时间必须晚于当前时间'
    return
  }
  emit('submit', lines.value.map(originalUrl => ({
    originalUrl,
    customCode: null,
    expiresAt: expiresAt.value ? toLocalApiDateTime(expiresAt.value) : null,
    groupId: groupId.value,
  })))
}

function onCancel(event: Event) {
  if (props.busy) event.preventDefault()
}

onMounted(() => {
  if (dialog.value && !dialog.value.open) dialog.value.showModal()
  void nextTick(() => urlInput.value?.focus())
})
onUnmounted(() => {
  if (dialog.value?.open) dialog.value.close()
})
</script>

<template>
  <dialog ref="dialog" class="batch-dialog" aria-labelledby="batch-title" aria-describedby="batch-desc"
    @close="emit('close')" @cancel="onCancel" @click.self="close">
    <header class="batch-head">
      <div class="batch-mark"><Icon name="list" :size="22" /></div>
      <div>
        <h2 id="batch-title">批量生成短链</h2>
        <p id="batch-desc">每行粘贴一个原网址，最多 100 条。系统会为每条地址生成独立短码。</p>
      </div>
      <button class="icon-button dialog-close" type="button" aria-label="关闭批量生成" :disabled="busy" @click="close">
        <Icon name="close" :size="19" />
      </button>
    </header>

    <form class="batch-form" novalidate @submit.prevent="submit">
      <div class="field">
        <label for="batch-urls">原网址</label>
        <textarea id="batch-urls" ref="urlInput" v-model="text" rows="6" spellcheck="false"
          placeholder="https://example.com/spring-sale&#10;https://example.com/weekend-read&#10;https://example.com/notes"
          aria-describedby="batch-count" @input="localError = ''"></textarea>
        <span id="batch-count" class="field-count">{{ lines.length ? `已识别 ${lines.length} 个有效格式的地址行` : '每行一个完整网址，包含 http:// 或 https://' }}</span>
      </div>

      <div class="batch-options">
        <div class="field">
          <label for="batch-group">归入分组 <span>选填</span></label>
          <div class="select-control">
            <Icon name="folder" :size="17" />
            <select id="batch-group" v-model="groupId" :title="selectedGroupTitle">
              <option :value="null">未分组</option>
              <option v-for="group in groups" :key="group.id" :value="group.id">{{ group.name }}</option>
            </select>
            <Icon name="down" :size="15" />
          </div>
        </div>
        <div class="field">
          <label for="batch-expiry">统一到期时间 <span>选填</span></label>
          <div class="date-control">
            <input id="batch-expiry" v-model="expiresAt" type="datetime-local" @input="localError = ''">
          </div>
        </div>
      </div>

      <p class="batch-hint">批量任务统一使用随机短码，整批一次提交；任一地址校验或生成失败时，不会留下部分结果。</p>
      <p v-if="localError || error" class="batch-error" role="alert">
        <Icon name="alert" :size="17" /><span>{{ localError || error }}</span>
      </p>

      <footer class="dialog-actions">
        <button class="secondary-button" type="button" :disabled="busy" @click="close">取消</button>
        <button class="primary-button" type="submit" :disabled="busy || !lines.length">
          <span v-if="busy" class="spinner spinner-small" aria-hidden="true"></span>
          <Icon v-else name="list" :size="17" />
          {{ busy ? '正在生成…' : lines.length ? `生成 ${lines.length} 条短链` : '生成短链' }}
        </button>
      </footer>
    </form>
  </dialog>
</template>

<style scoped>
.batch-dialog { width: min(calc(100% - 32px), 610px); max-height: calc(100dvh - 32px); margin: auto; padding: 0; overflow: auto; color: var(--ink); background: var(--paper); border: 1px solid var(--line); border-radius: 17px; box-shadow: 0 28px 80px -22px rgb(9 28 23 / 0.48); }
.batch-dialog::backdrop { background: rgb(7 24 20 / 0.56); backdrop-filter: blur(3px); }
.batch-head { display: flex; align-items: flex-start; gap: 13px; padding: 25px 26px 19px; border-bottom: 1px solid var(--line-soft); }
.batch-mark { display: inline-grid; place-items: center; flex: none; width: 43px; height: 43px; color: var(--pine-800); background: var(--lime-soft, #eef5dd); border: 1px solid #d7e2b5; border-radius: 12px; }
.batch-head > div:nth-child(2) { flex: 1; min-width: 0; }
.batch-head h2 { margin: 2px 0 0; font-size: 21px; font-weight: 680; line-height: 1.3; letter-spacing: -0.025em; }
.batch-head p { margin: 6px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.65; }
.dialog-close { flex: none; width: 38px; height: 38px; margin: -4px -6px 0 0; border-color: transparent; background: transparent; }
.batch-form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 17px; min-width: 0; padding: 21px 26px 23px; }
.field { display: grid; grid-template-columns: minmax(0, 1fr); gap: 7px; min-width: 0; }
.field label { color: var(--ink); font-size: 13px; font-weight: 630; }
.field label span { margin-left: 5px; color: var(--muted); font-size: 12px; font-weight: 450; }
.field textarea { width: 100%; min-width: 0; min-height: 142px; padding: 12px 13px; resize: vertical; color: var(--ink); font: inherit; font-size: 14px; line-height: 1.65; background: #fff; border: 1px solid #bdcbc4; border-radius: 10px; outline: none; }
.field textarea:focus, .select-control:focus-within, .date-control:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }
.field textarea::placeholder { color: var(--placeholder); opacity: 1; }
.field-count { color: var(--muted); font-size: 12px; line-height: 1.5; }
.batch-options { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 12px; min-width: 0; }
.select-control, .date-control { display: flex; align-items: center; width: 100%; min-width: 0; max-width: 100%; min-height: 44px; overflow: hidden; color: var(--ink-2); background: #fff; border: 1px solid #c7d3cc; border-radius: 9px; transition: border-color 150ms ease, box-shadow 150ms ease; }
.select-control { padding: 0 10px 0 11px; gap: 7px; }
.select-control > svg { flex: none; pointer-events: none; }
.select-control select { flex: 1 1 0; width: 0; min-width: 0; max-width: 100%; height: 42px; padding: 0 3px; overflow: hidden; color: var(--ink); font: inherit; font-size: 14px; text-overflow: ellipsis; white-space: nowrap; background: transparent; border: 0; outline: none; appearance: none; cursor: pointer; }
.date-control input { width: 100%; min-width: 0; min-height: 42px; padding: 0 11px; color: var(--ink); font: inherit; font-size: 13px; background: transparent; border: 0; outline: none; }
.batch-hint { margin: -3px 0 0; color: var(--muted); font-size: 12px; line-height: 1.6; }
.batch-error { display: flex; align-items: flex-start; gap: 8px; margin: -4px 0 0; color: #8a2a20; font-size: 13px; line-height: 1.55; }
.batch-error :deep(svg) { flex: none; margin-top: 1px; }
.dialog-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 9px; margin-top: 2px; }
.dialog-actions .secondary-button, .dialog-actions .primary-button { min-height: 43px; padding-inline: 17px; }

@media (max-width: 900px) {
  .dialog-close { width: 44px; height: 44px; }
  .dialog-actions .secondary-button, .dialog-actions .primary-button { min-height: 44px; }
}

@media (max-width: 600px) {
  .batch-head { padding: 20px 18px 16px; }
  .batch-form { padding: 18px; }
  .batch-options { grid-template-columns: minmax(0, 1fr); }
  .field textarea { font-size: 16px; }
  .select-control, .date-control, .date-control input { min-height: 46px; }
  .select-control select { height: 44px; }
  .batch-head p { font-size: 12px; }
}
</style>
