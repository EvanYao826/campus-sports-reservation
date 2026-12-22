<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import ActivityInfo from './ActivityInfo.vue'
import type { Activity } from './activity'
import StudentReceiptDialog from './StudentReceiptDialog.vue'
import { Bell, CalendarX2, ChevronRight, RefreshCw } from 'lucide-vue-next'
import { type Order, ApiError, api, fail, localTime, hour, useSession } from './api'

interface Notice {
  id:number; activityId:number|null; reservationNo:string|null; venueName:string; startTime:string; endTime:string
  kind:string; reason:string; createdAt:string; readAt:string|null; revision:number
}
const titles:Record<string,string> = {
  REGISTRATION_RELEASED:'管理员取消报名', ACTIVITY_APPROVED:'审核通过', ACTIVITY_REJECTED:'申报驳回', ACTIVITY_CHANGED:'活动安排变更', ACTIVITY_CANCELLED:'活动取消',
  LOCATION_UPDATED:'场地资料更新', UPCOMING:'即将开场', MAINTENANCE:'预约已取消', MAINTENANCE_REFUNDED:'维护取消 · 已退款',
  ADMIN_CANCELLED:'管理员取消预约', REFUNDED:'模拟退款已到账', COMPLETED:'已核实到场', NO_SHOW:'已标记爽约',
  CORRECTED_COMPLETED:'已更正为完成', CORRECTED_NO_SHOW:'已更正为爽约'
}
const session = useSession()
const activity=ref<Activity>()
const receipt = ref<Order>()
const items = ref<Notice[]>([]), busy = ref(false), failed = ref(false)
const unreadOnly = ref(false)
const visible = computed(() => unreadOnly.value ? items.value.filter(n => !n.readAt) : items.value)
async function load() {
  busy.value = true
  try {
    items.value = await api<Notice[]>('/notices/my')
    session.unread = items.value.filter(n => !n.readAt).length
    failed.value = false
  } catch (e) { failed.value = true; fail(e) }
  finally { busy.value = false }
}
function refresh() {
  if (!document.hidden && !busy.value && !receipt.value && !activity.value && !failed.value) load()
}
onMounted(()=>{ load(); window.addEventListener('focus',refresh) })
const timer=setInterval(refresh,30000)
onUnmounted(()=>{ clearInterval(timer); window.removeEventListener('focus',refresh) })
async function view(no:string|null, notice?:Notice) {
  if (busy.value) return
  busy.value = true
  try {
    if (notice?.activityId) {
      activity.value=await api<Activity>('/activities/'+notice.activityId)
    } else if (no) {
      const {items:orders,now}=await api<{items:Order[];now:string}>('/reservations/mine?no='+encodeURIComponent(no))
      session.offset=localTime(now)-Date.now()
      const order = orders.find(o => o.reservationNo === no)
      if (!order) throw Error('未找到该预约订单')
      // 刷新期间关闭弹窗时，忽略迟到的响应。
      if (!notice && receipt.value?.reservationNo !== no) return
      receipt.value = order
    }
    if (notice && !notice.readAt) {
      try {
        await api('/notices/'+notice.id+'/read',{revision:notice.revision},'PUT')
      } catch(e) {
        if(e instanceof ApiError && e.status===409) {
          receipt.value=undefined
          activity.value=undefined
          await load()
        }
        throw e
      }
      notice.readAt = new Date().toISOString()
      session.unread = items.value.filter(n => !n.readAt).length
    }
  } catch (e) { fail(e) }
  finally { busy.value = false }
}
</script>

<template>
  <section class="inbox">
    <div class="heading">
      <h1>我的消息</h1>
      <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
    </div>
    <div class="record-panel">
      <div class="record-tabs" role="group" aria-label="消息状态">
        <button :aria-pressed="!unreadOnly" @click="unreadOnly=false">全部消息</button>
        <button :aria-pressed="unreadOnly" @click="unreadOnly=true">未读{{session.unread?' ('+session.unread+')':''}}</button>
      </div>
      <div v-if="failed || !visible.length" class="empty" role="status">
        <Bell :size="30"/>{{busy?'正在加载…':failed?'加载失败，请刷新':unreadOnly?'没有未读消息':'暂无消息'}}
      </div>
      <button v-for="n in failed ? [] : visible" :key="n.id" class="notice" :class="{unread:!n.readAt}" :disabled="busy" aria-haspopup="dialog" @click="view(n.reservationNo,n)">
        <span class="symbol"><CalendarX2 v-if="n.kind.startsWith('MAINTENANCE') || n.kind==='ADMIN_CANCELLED'" :size="21"/><Bell v-else :size="21"/></span>
        <span class="content">
          <strong>{{n.venueName}}<span>{{n.kind==='UPCOMING' && localTime(n.startTime)<=Date.now()+session.offset?'请及时签到':titles[n.kind]}}</span><i v-if="!n.readAt">未读</i></strong>
          <span class="period">{{n.startTime.slice(0,10)}}　{{hour(n.startTime)}} – {{hour(n.endTime)}}</span>
          <span class="notice-reason">{{n.kind.startsWith('MAINTENANCE')?'维护原因　':n.kind.startsWith('CORRECTED')?'更正原因　':''}}{{n.reason}}</span>
        </span>
        <span class="end">
          <time :datetime="n.createdAt">{{n.createdAt.slice(0,16).replace('T',' ')}}</time>
          <span>{{n.activityId?'查看活动详情':'查看订单详情'}}<ChevronRight :size="15"/></span>
        </span>
      </button>
    </div>
    <ElDialog :model-value="!!activity" :title="activity?.title" width="540px" class="dialog activity-dialog" align-center @close="activity=undefined">
      <ActivityInfo v-if="activity" :item="activity"/>
      <RouterLink v-if="activity?.joined && activity.status==='APPROVED'" class="primary" to="/activities?scope=joined">管理我的报名</RouterLink>
    </ElDialog>
    <StudentReceiptDialog v-if="receipt" from-notice @signed="load" :order="receipt" :loading="busy"
                          @refresh="view(receipt.reservationNo)" @close="receipt=undefined"/>
  </section>
</template>

<style scoped>
.inbox { max-width:960px; margin:auto; }
.notice { width:100%; display:grid; grid-template-columns:auto minmax(0,1fr) auto; gap:16px; text-align:left;
  white-space:normal; padding:23px 24px; font-weight:400; }
.notice+.notice { border-top:1px solid var(--line); }
.notice:hover { background:#fffbf8; }
.notice:focus-visible { outline-offset:-3px; }
.symbol { display:grid; place-items:center; width:42px; height:42px; border-radius:50%; align-self:start;
  background:var(--soft); color:var(--muted); }
.unread .symbol { background:var(--tint); color:var(--accent); }
.content,.end { display:grid; gap:7px; line-height:1.45; }
.content { overflow-wrap:anywhere; }
strong { display:flex; flex-wrap:wrap; align-items:center; font-size:17px; gap:4px 10px; }
strong span { font-size:14px; color:var(--muted); font-weight:500; }
i { font:600 12px var(--font); color:var(--accent); background:var(--tint); border-radius:5px; padding:3px 7px; }
.period { font-size:15px; font-weight:500; }
.notice-reason,time { color:var(--muted); font-size:13px; }
.notice-reason { display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; }
.end { justify-items:end; align-content:space-between; align-self:stretch; }
.end span { display:flex; align-items:center; gap:4px; font-size:14px; color:var(--accent); font-weight:600; }
@media(max-width:740px) {
  .notice { padding:16px; grid-template-columns:minmax(0,1fr); gap:14px; }
  .symbol { display:none; }
  strong { font-size:16px; gap:5px 8px; }
  .end { display:flex; align-items:center; justify-content:space-between; flex-wrap:wrap; }
  .end span { font-size:13px; }
  time { font-size:12px; }
}
</style>
