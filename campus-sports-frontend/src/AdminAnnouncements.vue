<script setup lang="ts">
import { onMounted, ref, onUnmounted } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { Plus, RefreshCw } from 'lucide-vue-next'
import { api, fail, localTime, useSession, venueImage } from './api'
import { type Announcement, categories, stamp } from './announcement'
import { images } from './venueSettings'

const session=useSession()
const items=ref<Announcement[]>([])
const busy=ref(false), failed=ref(false), open=ref(false)
const clock=ref(Date.now())
const timer=setInterval(()=>clock.value=Date.now(),1000)
onUnmounted(()=>clearInterval(timer))
function state(a:Announcement) {
  if(a.status==='DRAFT') return '草稿'
  if(a.status==='WITHDRAWN') return '已撤下'
  const now=clock.value+session.offset
  if(a.expiresAt && localTime(a.expiresAt)<=now) return '已过期'
  return a.publishTime && localTime(a.publishTime)>now?'待发布':'已发布'
}
const blank=()=>({id:0,title:'',category:categories[0],cover:'',content:'',pinned:false,publishTime:'',expiresAt:'',revision:0})
const form=ref(blank())
function edit(a?:Announcement) {
  form.value=a ? {...blank(),...a,content:a.content || '',cover:a.cover || '',
    publishTime:a.publishTime || '',expiresAt:a.expiresAt || ''} : blank()
  open.value=true
}
async function load() {
  busy.value=true
  try {
    items.value=await api('/admin/announcements')
    failed.value=false
  } catch(e) { failed.value=true; fail(e) }
  finally { busy.value=false }
}
onMounted(load)
async function save(status:'DRAFT'|'PUBLISHED') {
  if(busy.value) return
  const {id,publishTime,expiresAt,cover,...rest}=form.value
  if(status==='DRAFT' && items.value.some(a=>a.id===id && a.status==='PUBLISHED')
    && !confirm('转为草稿后将停止对外展示，确认继续？')) return
  busy.value=true
  try {
    await api('/admin/announcements'+(id?'/'+id:''),{...rest,status,cover:cover||null,
      publishTime:publishTime||null,expiresAt:expiresAt||null},id?'PUT':'POST')
    open.value=false
    ElMessage.success(status==='DRAFT'?'草稿已保存':'已保存发布设置')
    await load()
  } catch(e){ fail(e) } finally { busy.value=false }
}
async function remove(a:Announcement) {
  const withdraw=a.status==='PUBLISHED'
  const action=withdraw?'撤下':'删除'
  if(busy.value || !confirm('确认'+action+'《'+a.title+'》？'+(withdraw?'':'删除后无法恢复。'))) return
  busy.value=true
  try {
    await api('/admin/announcements/'+a.id+(withdraw?'/withdraw':'')+'?revision='+a.revision,
      undefined,withdraw?'PUT':'DELETE')
    ElMessage.success('已'+action)
    await load()
  } catch(e){fail(e)} finally {busy.value=false}
}
</script>
<template>
  <section class="admin-content bulletins">
    <div class="heading">
      <h1>公告管理</h1>
      <div class="commands">
        <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
        <button class="primary" :disabled="busy" @click="edit()"><Plus :size="16"/>新建公告</button>
      </div>
    </div>
    <div v-if="failed || !items.length" class="empty">{{failed?'加载失败，请刷新':busy?'加载中…':'暂无公告'}}</div>
    <article v-else v-for="a in items" :key="a.id">
      <div class="summary">
        <small>{{a.category}} · {{state(a)}}{{a.pinned?' · 置顶':''}}</small>
        <h3>{{a.title}}</h3>
        <small v-if="a.publishTime">{{stamp(a.publishTime)}} 至 {{stamp(a.expiresAt)||'长期有效'}}</small>
      </div>
      <div class="commands">
        <button class="outline" :disabled="busy" @click="edit(a)">编辑</button>
        <button class="outline" :disabled="busy" @click="remove(a)">{{a.status==='PUBLISHED'?'撤下':'删除'}}</button>
      </div>
    </article>
    <ElDialog v-model="open" :title="form.id?'编辑公告':'新建公告'" width="620px" class="dialog"
      align-center :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
      <form class="editor" @submit.prevent="save('PUBLISHED')">
        <label>公告标题<input v-model.trim="form.title" required maxlength="128"></label>
        <div class="pair">
          <label>分类<select v-model="form.category"><option v-for="c in categories" :key="c">{{c}}</option></select></label>
          <label>封面<select v-model="form.cover"><option value="">无封面</option>
            <option v-for="(name,key) in images" :key="key" :value="key">{{name}}</option></select></label>
        </div>
        <img v-if="form.cover" :src="venueImage(form.cover)" alt="封面预览">
        <label>正文<textarea v-model="form.content" rows="5" required maxlength="10000"></textarea></label>
        <div class="pair">
          <label>发布时间<input v-model="form.publishTime" type="datetime-local" step="1"></label>
          <label>截止时间<input v-model="form.expiresAt" type="datetime-local" step="1"></label>
        </div>
        <small>按北京时间。发布时间留空立即发布，截止时间留空长期有效。</small>
        <label class="pin"><input v-model="form.pinned" type="checkbox">置顶公告</label>
        <div class="commands">
          <button type="button" class="outline" :disabled="busy" @click="open=false">取消</button>
          <button type="button" class="outline" :disabled="busy" @click="save('DRAFT')">存为草稿</button>
          <button class="primary" :disabled="busy">{{form.publishTime && localTime(form.publishTime)>clock+session.offset?'定时发布':'立即发布'}}</button>
        </div>
      </form>
    </ElDialog>
  </section>
</template>
<style scoped>
.heading { flex-wrap:wrap; }
.commands,article,.pin { display:flex; align-items:center; flex-wrap:wrap; gap:10px; }
.commands { justify-content:flex-end; }
article { background:white; border:1px solid var(--line); padding:16px; border-radius:12px; margin-top:12px; }
.summary { flex:1 1 220px; min-width:0; overflow-wrap:anywhere; }
.summary small:first-child { color:var(--accent); }
h3 { margin:6px 0; }
.editor,.pair,label:not(.pin) { display:grid; gap:12px; min-width:0; }
.pair { grid-template-columns:repeat(auto-fit,minmax(min(100%,220px),1fr)); }
.editor label { gap:6px; font-weight:600; }
.editor :is(input:not([type=checkbox]),textarea,select) { font:inherit; font-weight:400; min-width:0; width:100%; border:1px solid var(--line); border-radius:7px; padding:10px; }
.editor img { width:128px; border-radius:6px; }
</style>
