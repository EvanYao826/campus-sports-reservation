<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { ArrowRight, CalendarDays, ChevronRight, Clock3, MapPin, Plus, School, Search, UserRound, UsersRound } from 'lucide-vue-next'
import { ApiError, api, fail, useSession } from './api'
import { type Activity, cover, schedule, useActivityClock, reviewLabels } from './activity'
import Announcements from './Announcements.vue'
import ActivityInfo from './ActivityInfo.vue'

const props = defineProps<{preview?: boolean}>()
const route = useRoute(), router = useRouter()
const session = useSession()
const tabs = {published:'活动广场', announcements:'校园公告', joined:'我的报名', mine:'我的申报'}
const scope = computed(() => !props.preview && (route.query.scope==='announcements' || route.query.scope==='mine' || route.query.scope==='joined') ? route.query.scope : 'published')
const { started, state } = useActivityClock()
const items = ref<Activity[]>([]), selected = ref<Activity>()
const dialog = ref(false), loading = ref(false), failed = ref(false), busy = ref(false)
const search = ref('')
const visible = computed(() => props.preview ? items.value.filter(a=>!started(a)).slice(0,3) :
  items.value.filter(a=>[a.title,a.sport,a.location,a.organizer,a.leader].some(v=>v?.includes(search.value.trim()))))
let request = 0
async function load() {
  const token = ++request
  if(scope.value==='announcements') return
  loading.value = true
  failed.value = false
  try {
    const list = await api<Activity[]>('/activities?scope='+(props.preview?'recent':scope.value))
    if (token===request) {
      items.value = list
      if (dialog.value) {
        selected.value = list.find(a=>a.id===selected.value?.id)
        if (!selected.value) dialog.value=false
      }
    }
  } catch(e) {
    if (token===request) { failed.value=true; fail(e) }
  } finally { if (token===request) loading.value=false }
}
watch(scope, ()=>{ search.value=''; dialog.value=false; load() }, {immediate:true})
watch(()=>session.user?.id, ()=>{
  if (session.staff) return
  items.value=[]
  if (!session.user) dialog.value=false
  if (session.user || scope.value==='published') load()
})
function open(item: Activity) {
  selected.value=item
  dialog.value=true
}
async function register(item: Activity) {
  if (busy.value) return
  if (!session.user) return session.prompt('登录后继续报名，提交前请确认活动信息')
  busy.value=true
  try {
    const path='/activities/'+item.id+'/registration'
    try {
      await api(path,item.joined ? undefined : {revision:item.revision},item.joined ? 'DELETE' : 'PUT')
    } catch(e) {
      if (!(e instanceof ApiError) || !e.conflicts?.length) throw e
      const times=e.conflicts.map(c=>c.name+'　'+c.startTime.slice(0,16).replace('T',' ')+' – '+c.endTime.slice(0,16).replace('T',' '))
      if (!confirm('以下安排与本活动重叠，仍要报名吗？\n'+times.join('\n'))) return
      await api(path,{revision:item.revision,conflicts:e.conflicts},'PUT')
    }
    ElMessage.success(item.joined ? '已取消报名' : '报名成功，可在「我的报名」中查看')
    dialog.value=false
  } catch(e) { fail(e); dialog.value=false }
  finally { busy.value=false; await load() }
}
</script>
<template>
  <section class="events">
    <div v-if="preview" class="section-title">
      <h2>近期活动</h2><RouterLink to="/activities">全部活动 <ArrowRight :size="16"/></RouterLink>
    </div>
    <template v-else>
      <div class="heading">
        <h1>活动中心</h1>
        <RouterLink v-if="scope!=='announcements'" class="primary" to="/activities/new"><Plus :size="17"/>申报活动</RouterLink>
      </div>
      <div class="toolbar">
        <div class="categories" role="group" aria-label="活动列表">
          <button v-for="(label,key) in tabs" :key="key" :class="{active:scope===key}" :aria-pressed="scope===key"
            @click="scope===key ? load() : router.push({query:key==='published'?{}:{scope:key}})">{{label}}</button>
        </div>
        <label v-if="scope!=='announcements'" class="search"><Search :size="17"/><input type="search" v-model="search" placeholder="搜索活动、单位或地点" aria-label="搜索活动"></label>
      </div>
    </template>
    <Announcements v-if="scope==='announcements'"/>
    <div v-else-if="loading" class="empty">正在加载活动…</div>
    <div v-else-if="failed" class="empty">活动加载失败<button @click="load">重新加载</button></div>
    <div v-else-if="!visible.length" class="empty">
      {{search?'没有匹配的活动':scope==='mine'?'你还没有申报活动':scope==='joined'?'你还没有报名活动':'暂无即将开始的活动'}}
      <button v-if="search" @click="search=''">清空搜索</button>
      <RouterLink v-else-if="scope==='joined'" to="/activities">去活动广场</RouterLink>
      <RouterLink v-else-if="preview" to="/activities/new">申报活动</RouterLink>
    </div>
    <div v-else-if="preview" class="agenda">
      <button v-for="a in visible" :key="a.id" class="event" @click="open(a)">
        <time :datetime="a.startTime">{{Number(a.startTime.slice(5,7))}}月{{Number(a.startTime.slice(8,10))}}日</time>
        <strong>{{a.title}}</strong>
        <small><Clock3 :size="15"/>{{schedule(a, false)}}</small>
        <small><MapPin :size="15"/>{{a.location}}</small>
        <span>{{state(a)}}</span>
        <ChevronRight :size="17"/>
      </button>
    </div>
    <div v-else class="grid event-grid">
      <article v-for="a in visible" :key="a.id" class="venue event">
        <button class="photo" :aria-label="'查看'+a.title" @click="open(a)">
          <img :src="cover(a.sport)" alt=""><span>{{a.sport}}</span>
          <span class="event-status" :class="a.status">{{scope==='mine' ? reviewLabels[a.status] : state(a)}}</span>
        </button>
        <div class="body">
          <h3>{{a.title}}</h3>
          <p><CalendarDays :size="16"/>{{schedule(a)}}</p>
          <p><MapPin :size="16"/>{{a.location}}</p>
          <p><School :size="16"/>举办单位　{{a.organizer}}</p>
          <p v-if="a.leader"><UserRound :size="16"/>负责人　{{a.leader}}</p>
          <p v-if="a.reviewReason" class="reason">驳回原因　{{a.reviewReason}}</p>
        </div>
        <div class="bottom">
          <small><UsersRound :size="16"/>已报名 {{a.count}} / {{a.capacity}} 人</small>
          <button @click="open(a)">查看详情 <ArrowRight :size="15"/></button>
        </div>
      </article>
    </div>
    <ElDialog v-model="dialog" width="540px" :title="selected?.title" class="dialog activity-dialog" align-center>
      <template v-if="selected">
        <ActivityInfo :item="selected"/>
        <div v-if="selected.status==='APPROVED'" class="confirm">
          <span>{{started(selected) ? state(selected) : '开始前可报名或取消'}}</span>
          <button :class="selected.joined?'outline':'primary'" :disabled="busy || loading || started(selected) || (!selected.joined && selected.count>=selected.capacity)"
            @click="register(selected)">{{started(selected)?'报名已截止':selected.joined?'取消报名':selected.count>=selected.capacity?'已满员':'立即报名'}}</button>
        </div>
        <RouterLink v-else-if="selected.status==='REJECTED'" class="primary wide" :to="{path:'/activities/new', query:{from:selected.id}}">修改后重新申报</RouterLink>
      </template>
    </ElDialog>
  </section>
</template>
