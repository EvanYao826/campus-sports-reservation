<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { RefreshCw, Search, ChevronRight, ChevronLeft, ChevronDown, FileSearch, FileText,
  RotateCcw, Copy, CalendarDays, SlidersHorizontal, ArrowRight, CircleAlert } from 'lucide-vue-next'
import { ElMessage } from 'element-plus'
import { api, fail, hour, localTime, venueImage } from './api'
import type { Overview } from './admin'
import { views, payments, refunds, price, type OrderRow } from './orderAdmin'
import OrderDetailDialog from './OrderDetailDialog.vue'

const props = defineProps<{overview:Overview}>()
const emit = defineEmits<{refresh:[]}>()
const route = useRoute(), router = useRouter()
const view = route.path === '/admin/payments' ? 'payments' : route.path === '/admin/refunds' ? 'refunds' : 'orders'
const config = views[view]
const canViewVenues = computed(()=>props.overview.permissions.includes('VENUE_VIEW'))
const venues = ref<{id:number; name:string}[]>([])
const blank = () => ({keyword:'', status:'', venueId:'', from:'', to:''})
const filters = ref(blank())
const selected = ref('')
const sheet = ref<HTMLElement>()
const verify = ref(false)
const dashboardScope = ref(typeof route.query.scope==='string' ? route.query.scope : undefined)
const shortcuts = [{key:'',name:'全部订单'},{key:'today',name:'今日订单'},{key:'CHECKIN_DUE',name:'待签到'},{key:'VERIFY',name:'漏签处理'}]
const shortcut = ref('')
function quick(key:string) {
  filters.value=blank()
  if (key==='today') filters.value.from=filters.value.to=props.overview.updatedAt.slice(0,10)
  else filters.value.status=key
  search()
  shortcut.value=key
}
function openRow(o:OrderRow, action=false) {
  verify.value=action && actionLabel(o)==='核实到场'
  selected.value=o.reservationNo
}
const expanded = ref(Boolean(dashboardScope.value))
const filterCount = computed(()=>[filters.value.status, filters.value.venueId, filters.value.from || filters.value.to].filter(Boolean).length)
const rows = ref<OrderRow[]>([]), total = ref(0), page = ref(1), size = ref(10)
const finance = computed(()=>props.overview.permissions.includes('FINANCE_VIEW') && rows.value[0]?.amount != null)
const pages = computed(()=>Math.max(1, Math.ceil(total.value / size.value)))
const busy = ref(false), error = ref(false)
const number = (o:OrderRow) => view==='orders' ? o.reservationNo : view==='payments' ? o.paymentNo! : o.refundNo!
const status = (o:OrderRow) => view==='orders' ? o.attendance || o.status : view==='payments' ? o.paymentStatus! : o.refundStatus!
const date = (o:OrderRow) => view==='orders' ? o.startTime
  : view==='payments' ? o.paymentCreatedAt || o.paidAt : o.refundCreatedAt || o.refundedAt
const extra = (o:OrderRow) => view==='orders' ? o.createdAt : view==='payments' ? o.paidAt : o.refundedAt
const pageNumbers = computed(()=>{
  if (pages.value<=7) return Array.from({length:pages.value}, (_,i)=>i+1)
  const first = Math.max(2, Math.min(page.value-1, pages.value-3))
  const middle = [first, first+1, first+2]
  return [1, ...(first>2 ? [null] : []), ...middle, ...(first+2<pages.value-1 ? [null] : []), pages.value]
})
async function copyNumber(o:OrderRow) {
  try {
    await navigator.clipboard.writeText(number(o))
    ElMessage.success(config.number+'已复制')
  } catch {
    ElMessage.warning('无法访问剪贴板，请在订单详情中复制')
  }
}
function actionLabel(o:OrderRow) {
  if (view==='orders' && props.overview.permissions.includes('ORDER_CHECKIN')) {
    if (o.attendance==='CHECKIN_DUE' || o.attendance==='CHECKIN_LATE') return '人工补签'
    if (o.attendance==='VERIFY') return '核实到场'
  }
  return '订单详情'
}
function overdue(o:OrderRow) {
  return view==='orders' && o.attendance==='VERIFY' && localTime(props.overview.updatedAt)-localTime(o.endTime)>=86400000
}
function note(o:OrderRow) {
  if (view==='refunds') return o.refundReason
  if (view==='payments') return
  if (o.refundStatus) return refunds[o.refundStatus]
  if (o.paymentStatus==='SUCCESS' && o.status==='CANCELLED') return '不退款'
  if (o.status==='CONFIRMED' && o.paymentStatus) return payments[o.paymentStatus]
}
const applied = ref(blank())
const filtered = computed(()=>Object.values(applied.value).some(Boolean))
let sequence = 0
async function load(target=1) {
  const ticket = ++sequence
  busy.value = true
  error.value = false
  try {
    const params = new URLSearchParams({view,page:String(target),size:String(size.value)})
    for (const [key,value] of Object.entries(applied.value)) if (value) params.set(key,value)
    const data = await api<{items:OrderRow[]; total:number}>('/admin/orders?'+params)
    if (ticket!==sequence) return
    total.value = data.total
    if (target>pages.value) return await load(pages.value)
    page.value = target
    rows.value = data.items
    if (data.items.length && props.overview.permissions.includes('FINANCE_VIEW') !== (data.items[0].amount != null)) {
      emit('refresh')
    }
  } catch(e) {
    if (ticket!==sequence) return
    rows.value=[]
    total.value=0
    error.value=true
    fail(e)
    emit('refresh')
  } finally {
    if (ticket===sequence) busy.value=false
  }
}
async function changePage(target:number) {
  await load(target)
  await nextTick()
  sheet.value?.scrollIntoView({block:'start'})
}
function search() {
  if (filters.value.from && filters.value.to && filters.value.from>filters.value.to) {
    ElMessage.warning('结束日期不能早于开始日期')
    return
  }
  shortcut.value=filters.value.status && !filters.value.from && !filters.value.to ? filters.value.status : ''
  dashboardScope.value=undefined
  applied.value = {...filters.value}
  load()
}
function reset() {
  if (route.query.scope || route.query.no) return router.replace(route.path)
  expanded.value=false
  filters.value=blank()
  search()
}
async function loadVenues() {
  if (!canViewVenues.value) return
  try { venues.value=await api('/admin/orders/venues') }
  catch(e){ venues.value=[]; fail(e) }
}
function refresh() {
  emit('refresh')
  loadVenues()
  load(page.value)
}
function refreshAttendance() {
  if (view==='orders' && !document.hidden && !busy.value && !selected.value) load(page.value)
}
const refreshTimer=setInterval(refreshAttendance,30000)
onUnmounted(()=>{
  clearInterval(refreshTimer)
  window.removeEventListener('focus',refreshAttendance)
})
onMounted(()=>{
  window.addEventListener('focus',refreshAttendance)
  if (view==='orders') {
    if (typeof route.query.keyword==='string') filters.value.keyword=route.query.keyword
    if (route.query.scope==='today') {
      filters.value.from=filters.value.to=props.overview.updatedAt.slice(0,10)
    } else if (route.query.scope==='due') filters.value.status='CHECKIN_DUE'
    else if (route.query.scope==='using') filters.value.status='IN_USE'
    else if (route.query.scope==='verify') filters.value.status='VERIFY'
    else if (route.query.scope==='pending') filters.value.status='PENDING_PAYMENT'
    if (typeof route.query.no==='string' && /^[0-9a-f]{32}$/.test(route.query.no)) selected.value=route.query.no
  }
  if(typeof route.query.venueId==='string') {
    filters.value.venueId=route.query.venueId
    expanded.value=true
  }
  if (route.query.scope==='report' && typeof route.query.from==='string' && typeof route.query.to==='string') {
    filters.value.from=route.query.from
    filters.value.to=route.query.to
    filters.value.status={orders:'VALID',payments:'RECEIVED',refunds:'RETURNED'}[view]
    if(view==='orders' && typeof route.query.status==='string' && Object.hasOwn(config.labels,route.query.status)) {
      filters.value.status=route.query.status
    }
  }
  if (view==='refunds' && route.query.scope==='overdue') filters.value.status='OVERDUE'
  if (view==='refunds' && route.query.scope==='failed') filters.value.status='FAILED'
  shortcut.value=dashboardScope.value==='today'?'today':filters.value.status
  applied.value={...filters.value}
  loadVenues()
  load()
})
</script>

<template>
  <section class="admin-content ledger">
    <div class="heading">
      <div class="title">
        <h1>{{config.title}}</h1>
        <span class="count" aria-live="polite">{{error?'加载失败':busy && !rows.length?'查询中':'共 '+total+' 条'}}</span>
      </div>
      <button class="outline" :disabled="busy" @click="refresh"><RefreshCw :size="17" :class="{spinning:busy}"/>刷新</button>
    </div>

    <div v-if="view==='orders'" class="quick" role="group" aria-label="订单快捷筛选">
      <button v-for="s in shortcuts" :key="s.key" :aria-pressed="s.key===shortcut && (!!s.key || !filtered)" @click="quick(s.key)">{{s.name}}</button>
    </div>
    <form class="ledger-filters" :class="{expanded,limited:!canViewVenues}" @submit.prevent="search">
      <div class="field keyword">
        <label for="ledger-search">关键词</label>
        <span class="control">
          <button aria-label="搜索" :disabled="busy"><Search :size="18"/></button>
          <input id="ledger-search" type="search" enterkeyhint="search" v-model.trim="filters.keyword" aria-label="搜索记录" maxlength="128"
            :placeholder="config.number+'、场地或预约人'">
        </span>
      </div>
      <button type="button" class="outline toggle" @click="expanded=!expanded" :aria-expanded="expanded">
        <SlidersHorizontal :size="16"/>筛选{{filterCount?' ('+filterCount+')':''}}
      </button>
      <label v-if="canViewVenues" class="field venue-field">
        <span>预约场地</span>
        <span class="control choice">
          <select v-model="filters.venueId" aria-label="选择场地">
            <option value="">全部场地</option>
            <option v-for="v in venues" :key="v.id" :value="String(v.id)">{{v.name}}</option>
          </select>
          <ChevronDown :size="16"/>
        </span>
      </label>
      <label class="field status-field">
        <span>{{config.state}}</span>
        <span class="control choice">
          <select v-model="filters.status" aria-label="选择状态">
            <option value="">全部状态</option>
            <option v-for="(label,key) in config.labels" :key="key" :value="key">{{label}}</option>
          </select>
          <ChevronDown :size="16"/>
        </span>
      </label>
      <div class="field dates">
        <span>{{filters.status==='RECEIVED'?'实际收款日期':filters.status==='RETURNED'?'实际到账日期':config.date}}</span>
        <div class="control range">
          <label v-for="key in (['from','to'] as const)" :key="key">
            <ArrowRight v-if="key==='to'" :size="16"/>
            <span class="date-input">
              <span :class="{placeholder:!filters[key]}" aria-hidden="true">{{filters[key] || (key==='from'?'开始日期':'结束日期')}}</span>
              <input type="date" v-model="filters[key]" :aria-label="key==='from'?'开始日期':'结束日期'">
            </span>
            <CalendarDays v-if="key==='to'" :size="17"/>
          </label>
        </div>
      </div>
      <div class="buttons">
        <button class="primary" :disabled="busy"><Search :size="16"/>查询</button>
        <button type="button" class="outline" @click="reset"><RotateCcw :size="15"/>重置</button>
      </div>
    </form>

    <div v-if="dashboardScope" class="scope-note">
      <template v-if="dashboardScope==='report'">
        <span>{{config.labels[applied.status]}} · {{applied.from}} 至 {{applied.to}}</span>
        <RouterLink v-if="view!=='orders'" :to="{path:view==='payments'?'/admin/refunds':'/admin/payments', query:route.query}">{{view==='payments'?'查看同期退款':'查看同期收款'}}</RouterLink>
      </template>
      <span v-else>{{dashboardScope==='overdue'?'退款待处理满 15 分钟或登记时间未知':dashboardScope==='today'?'今日预约总量':dashboardScope==='due'?'当前待签到':dashboardScope==='using'?'正在使用':dashboardScope==='verify'?'漏签待核实':dashboardScope==='failed'?'退款失败':'待支付订单'}}</span>
      <button @click="reset">查看全部</button>
    </div>
    <div ref="sheet" class="sheet" :aria-busy="busy">
      <table v-if="rows.length" :aria-label="config.title" :aria-busy="busy">
        <thead>
          <tr>
            <th scope="col">场地 / {{config.number}}</th>
            <th scope="col">预约人</th>
            <th scope="col">{{config.time}}</th>
            <th v-if="view!=='orders'" scope="col" class="extra">{{config.extra}}</th>
            <th scope="col" v-if="finance" class="sum">{{config.amount}}</th>
            <th scope="col" class="state">{{config.state}}</th>
            <th scope="col" class="order-action">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="o in rows" :key="number(o)">
            <td class="place">
              <div class="venue-info">
                <img :src="venueImage(o.image)" alt="" loading="lazy">
                <div>
                  <button type="button" class="name" :title="o.name" @click="openRow(o)">{{o.name}}</button>
                  <button type="button" class="reference" :title="number(o)" :aria-label="'复制'+config.number+' '+number(o)" @click="copyNumber(o)">
                    <span>{{number(o).slice(0,8)}}…{{number(o).slice(-6)}}</span><Copy :size="14" aria-hidden="true"/>
                  </button>
                </div>
              </div>
            </td>
            <td class="person" data-label="预约人"><span>{{o.student}}</span><small>{{o.username}}</small></td>
            <td class="time" :data-label="config.time">
              <span>{{date(o)?.slice(0,10) || '未记录'}}</span>
              <small v-if="view==='orders'">{{hour(o.startTime)}} – {{hour(o.endTime)}}</small>
              <small v-else-if="date(o)">{{date(o)?.slice(11,19)}}</small>
            </td>
            <td v-if="view!=='orders'" class="extra" :data-label="config.extra">
              <template v-if="extra(o)">
                <span>{{extra(o)?.slice(0,10)}}</span><small>{{extra(o)?.slice(11,19)}}</small>
              </template>
              <span v-else class="dash">—</span>
            </td>
            <td v-if="finance" class="sum">
              <strong>{{price(view==='refunds'?o.refundAmount!:o.amount!)}}</strong>
              <small v-if="note(o)" :title="note(o)">{{note(o)}}</small>
            </td>
            <td class="state"><span class="badge" :class="status(o)">{{config.labels[status(o)]}}</span>
              <small v-if="overdue(o)" class="late">已超 24 小时</small>
            </td>
            <td class="order-action">
              <button class="order-detail-link" type="button" aria-haspopup="dialog" @click="openRow(o,true)">
                <FileText :size="16" aria-hidden="true"/>{{actionLabel(o)}}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-else class="empty" role="status">
        <RefreshCw v-if="busy" :size="30" class="spinning"/>
        <CircleAlert v-else-if="error" :size="34"/>
        <FileSearch v-else :size="38"/>
        <strong>{{busy?'查询中…':error?'查询失败':filtered?'没有符合条件的记录':config.empty}}</strong>
        <button v-if="error" @click="refresh">重新加载</button>
        <button v-else-if="!busy && filtered" @click="reset">清空筛选</button>
      </div>
      <footer v-if="rows.length">
        <span>第 {{(page-1)*size+1}}–{{(page-1)*size+rows.length}} 条，共 {{total}} 条</span>
        <select v-model.number="size" aria-label="每页条数" :disabled="busy" @change="changePage(1)">
          <option v-for="n in [10,20,50]" :key="n" :value="n">{{n}} 条 / 页</option>
        </select>
        <nav aria-label="翻页">
          <button aria-label="上一页" :disabled="page<=1 || busy" @click="changePage(page-1)"><ChevronLeft :size="17"/></button>
          <template v-for="(n,i) in pageNumbers" :key="i">
            <button v-if="n" :aria-current="page===n?'page':undefined" :disabled="busy" @click="changePage(n)">{{n}}</button>
            <span v-else>…</span>
          </template>
          <span class="mobile-page">{{page}} / {{pages}}</span>
          <button aria-label="下一页" :disabled="page>=pages || busy" @click="changePage(page+1)"><ChevronRight :size="17"/></button>
        </nav>
      </footer>
    </div>
    <OrderDetailDialog v-if="selected" :no="selected" :verify="verify" @close="selected=''" @changed="refresh"/>
  </section>
</template>
<style scoped src="./styles/ledger.css"></style>
