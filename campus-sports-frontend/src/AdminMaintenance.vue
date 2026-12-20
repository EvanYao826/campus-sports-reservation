<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { CalendarClock, CheckCircle2, ChevronDown, CircleAlert, Plus, RefreshCw, Wrench, Zap } from 'lucide-vue-next'
import { api, fail, hour, venueImage, type Venue } from './api'

const emit = defineEmits(['changed'])
const labels = {PLANNED:'计划中', ACTIVE:'进行中', ENDED:'已结束', REVOKED:'已撤销'}
interface Plan {
  id:number; venueId:number; venueName:string; startTime:string; endTime:string; reason:string
  status:keyof typeof labels; affected:number; operator:string; createdAt:string
  revokedBy?:string; revokedAt?:string; replacesId?:number
}
interface Preview { free:number; unpaid:number; paid:number; refundTotal?:number; affected:number; previewKey:string }
const path = '/admin/maintenance'
const plans = ref<Plan[]>([]), venues = ref<Venue[]>([])
const busy = ref(false), failed = ref(false), editing = ref(false), revoking = ref<Plan>()
const filter = ref(''), preview = ref<Preview>()
const expanded = ref<number>()
const venueMap = computed(() => new Map(venues.value.map(v => [v.id,v])))
const current = (p:Plan) => p.status==='ACTIVE' || p.status==='PLANNED'
const visible = computed(() => plans.value.filter(p => !filter.value || p.status === filter.value)
  .sort((a,b) => Number(current(b))-Number(current(a)) || (current(a) ? a.startTime.localeCompare(b.startTime) : b.id-a.id)))
const draft = ref({venueId:0, immediate:false, startTime:'', endTime:'', reason:'', replaceId:undefined as number|undefined})
const stamp = (time:string) => time.slice(0,16).replace('T',' ')
const period = (p:Pick<Plan,'startTime'|'endTime'>) => stamp(p.startTime)+' – '+(p.startTime.slice(0,10)===p.endTime.slice(0,10)
  ? p.endTime.slice(11,16) : stamp(p.endTime))

async function load() {
  busy.value = true
  try {
    const [items,options] = await Promise.all([api<Plan[]>(path),api<Venue[]>('/admin/venues')])
    plans.value = items
    venues.value = options
    failed.value = false
  } catch (e) { failed.value = true; fail(e) }
  finally { busy.value = false }
}
onMounted(load)
function edit(p?:Plan) {
  draft.value = {venueId:p?.venueId ?? venues.value[0].id, immediate:false, startTime:p?.startTime.slice(0,16) ?? '',
    endTime:p?.endTime.slice(0,16) ?? '', reason:p?.reason ?? '', replaceId:p?.id}
  preview.value = undefined
  editing.value = true
}
async function submit() {
  if (busy.value) return
  const body = {...draft.value, startTime:draft.value.immediate ? null : draft.value.startTime}
  busy.value = true
  try {
    if (!preview.value) {
      preview.value = await api<Preview>(path+'/preview',body)
      return
    }
    const result = await api<{affected:number}>(path,{...body,previewKey:preview.value.previewKey})
    editing.value = false
    filter.value = ''
    ElMessage.success(result.affected ? '已取消 '+result.affected+' 笔预约并通知学生' : '维护已登记')
    emit('changed')
    await load()
  } catch (e) { preview.value = undefined; fail(e) }
  finally { busy.value = false }
}
async function revoke() {
  if (!revoking.value || busy.value) return
  busy.value = true
  try {
    await api(path+'/'+revoking.value.id+'/revoke',{},'PUT')
    revoking.value = undefined
    ElMessage.success('维护已撤销')
    await load()
  } catch (e) { fail(e) }
  finally { busy.value = false }
}
</script>

<template>
  <section class="admin-content maintenance">
    <div class="heading">
      <h1>场地维护</h1>
      <div class="tools">
        <button class="outline" aria-label="刷新" title="刷新" :disabled="busy" @click="load"><RefreshCw :size="16"/></button>
        <button class="primary" :disabled="busy || failed || !venues.length" @click="edit()"><Plus :size="17"/>新增维护</button>
      </div>
    </div>
    <div class="record-panel">
      <div class="record-tabs" role="group" aria-label="维护状态">
        <button :aria-pressed="!filter" @click="filter=''">全部<small>{{plans.length}}</small></button>
        <button v-for="(text,code) in labels" :key="code" :aria-pressed="filter===code" @click="filter=code">
          {{text}}<small v-if="code==='PLANNED'||code==='ACTIVE'">{{plans.filter(p=>p.status===code).length}}</small>
        </button>
      </div>
      <div v-if="failed" class="empty">维护记录加载失败<button @click="load">重新加载</button></div>
      <div v-else-if="!visible.length" class="empty">
        <Wrench :size="30"/>
        <span>{{busy?'正在加载…':!venues.length?'暂无负责的场地':filter?'暂无该状态的维护记录':'暂无维护计划'}}</span>
      </div>
      <template v-else>
        <div class="plan-grid titles" aria-hidden="true">
          <span>场地与原因</span><span>维护时段</span><span>状态</span><span>取消预约</span><span>操作</span>
        </div>
        <article v-for="p in visible" :key="p.id" class="plan">
          <div class="plan-grid">
            <div class="place">
              <img v-if="venueMap.has(p.venueId)" :src="venueImage(venueMap.get(p.venueId)!.image)" alt="" loading="lazy">
              <div>
                <h3>{{p.venueName}}</h3>
                <p :class="{short:expanded!==p.id}">{{p.reason}}</p>
              </div>
            </div>
            <div class="period">
              <template v-if="p.startTime.slice(0,10)===p.endTime.slice(0,10)">
                <span>{{p.startTime.slice(0,10)}}</span><b>{{hour(p.startTime)}} – {{hour(p.endTime)}}</b>
              </template>
              <template v-else><span>{{stamp(p.startTime)}}</span><span>至 {{stamp(p.endTime)}}</span></template>
            </div>
            <span class="state" :class="p.status">{{labels[p.status]}}</span>
            <span class="affected" :class="{none:!p.affected}"><span>取消预约 </span>{{p.affected}} 笔</span>
            <div class="operations">
              <button v-if="p.status==='PLANNED'" :disabled="busy" @click="edit(p)">编辑</button>
              <button v-if="current(p)" class="revoke" :disabled="busy" @click="revoking=p">撤销</button>
              <button :aria-expanded="expanded===p.id" @click="expanded=expanded===p.id?undefined:p.id">
                {{expanded===p.id?'收起':'详情'}}<ChevronDown :size="15"/>
              </button>
            </div>
          </div>
          <div v-if="expanded===p.id" class="history">
            <span>计划 #{{p.id}}<template v-if="p.replacesId"> · 替代 #{{p.replacesId}}</template></span>
            <span>登记人 {{p.operator}}　{{p.createdAt && stamp(p.createdAt)}}</span>
            <span v-if="p.revokedAt">撤销人 {{p.revokedBy}}　{{stamp(p.revokedAt)}}</span>
          </div>
        </article>
      </template>
    </div>

    <ElDialog v-model="editing" :title="preview?'确认维护影响':draft.replaceId?'编辑维护计划':'新增维护'" class="dialog"
              width="560px" align-center :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy">
      <form class="venue-form" @submit.prevent="submit">
        <fieldset v-if="!preview" :disabled="busy">
          <label>场地<select v-model="draft.venueId" :disabled="!!draft.replaceId">
            <option v-for="v in venues" :key="v.id" :value="v.id">{{v.name}}</option>
          </select></label>
          <div role="group" aria-label="开始方式" class="timing">
            <button type="button" :aria-pressed="!draft.immediate" @click="draft.immediate=false"><CalendarClock :size="16"/>计划维护</button>
            <button type="button" :aria-pressed="draft.immediate" @click="draft.immediate=true"><Zap :size="16"/>立即关闭</button>
          </div>
          <div class="dates" :class="{instant:draft.immediate}">
            <label v-if="!draft.immediate">开始时间<input v-model="draft.startTime" type="datetime-local" required></label>
            <label>结束时间<input v-model="draft.endTime" type="datetime-local" required></label>
          </div>
          <small>北京时间 · 结束后按原规则开放</small>
          <label><span>维护原因 <small>学生可见</small></span><textarea v-model.trim="draft.reason" required maxlength="255" rows="2" placeholder="例如，场馆照明检修"></textarea></label>
        </fieldset>
        <template v-else>
          <div class="record-result" role="status" :class="preview.affected?'warning':'success'">
            <template v-if="preview.affected"><CircleAlert :size="21"/>确认后立即取消 {{preview.affected}} 笔预约</template>
            <template v-else><CheckCircle2 :size="21"/>没有需要取消的预约</template>
          </div>
          <dl class="record-fields">
            <dt>场地</dt><dd><b>{{venueMap.get(draft.venueId)?.name}}</b></dd>
            <dt>维护时段</dt><dd>{{draft.immediate?'即刻至 '+stamp(draft.endTime):period(draft)}}</dd>
            <dt>原因</dt><dd>{{draft.reason}}</dd>
          </dl>
          <p v-if="preview.affected">免费 {{preview.free}} 单，待支付 {{preview.unpaid}} 单，已支付 {{preview.paid}} 单。<span v-if="preview.refundTotal!=null">预计退款 ¥{{preview.refundTotal.toFixed(2)}}。</span>以执行时的支付状态为准。</p>
          <p v-if="preview.affected">系统会通知学生，关闭待支付单，已付款项将全额模拟退回。已取消的预约无法恢复。</p>
          <p v-else-if="draft.replaceId">调整计划不会恢复此前取消的预约。</p>
        </template>
        <div class="record-footer">
          <button type="button" class="outline" :disabled="busy" @click="preview ? preview=undefined : editing=false">{{preview?'返回修改':'取消'}}</button>
          <button class="primary" :disabled="busy" type="submit">{{preview?'确认执行维护':'预览影响'}}</button>
        </div>
      </form>
    </ElDialog>
    <ElDialog :model-value="!!revoking" title="撤销维护？" class="dialog" width="430px" align-center
              @update:model-value="revoking=undefined" :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy">
      <template v-if="revoking">
        <h3>{{revoking.venueName}}</h3>
        <p>{{period(revoking)}}</p>
        <div>撤销后按原规则开放预约。<template v-if="revoking.affected">已取消的 {{revoking.affected}} 笔预约不会恢复，退款不受影响。</template></div>
        <div class="record-footer">
          <button class="outline" :disabled="busy" @click="revoking=undefined">返回</button>
          <button class="primary" :disabled="busy" @click="revoke">确认撤销</button>
        </div>
      </template>
    </ElDialog>
  </section>
</template>

<style scoped>
.maintenance { container-type:inline-size; min-width:0; }
.tools,.place,.operations,.state,.history { display:flex; align-items:center; }
.tools { gap:10px; }
.tools .outline { padding:0 12px; }
.plan-grid {
  display:grid; align-items:center; gap:16px; padding:20px 24px; font-size:14px;
  grid-template-columns:minmax(0,1.6fr) minmax(155px,1fr) 92px 80px 155px;
}
.titles { padding-block:13px; color:var(--muted); background:#f7f9fb; font-size:13px; }
.titles span:last-child { text-align:right; padding-right:5px; }
.plan + .plan { border-top:1px solid var(--line); }
.plan:hover { background:#fdfbf9; }
.place { gap:14px; min-width:0; }
.place img { width:72px; height:54px; object-fit:cover; border-radius:8px; }
.place>div { min-width:0; overflow-wrap:anywhere; }
.place h3 { font-size:16px; line-height:1.45; }
.place p { margin-top:4px; font-size:13px; }
.short { white-space:nowrap; overflow:hidden; text-overflow:ellipsis; }
.period { display:grid; gap:6px; }
.period span:last-child,.affected.none { color:var(--muted); }
.state { width:fit-content; gap:6px; background:var(--soft); color:var(--muted); padding:5px 10px; border-radius:20px; font-size:13px; white-space:nowrap; }
.state::before { content:''; width:6px; height:6px; border-radius:50%; background:currentColor; }
.state.PLANNED { background:#eaf2ff; color:#275ba3; }
.state.ACTIVE { background:#fff1df; color:#97520c; }
.affected { font-weight:600; }
.affected span { display:none; }
.operations { justify-content:flex-end; gap:12px; }
.operations button { min-height:36px; gap:3px; font-size:14px; }
.operations .revoke { color:var(--accent); }
.operations button:last-child { color:var(--muted); }
.operations button:hover { text-decoration:underline; }
.operations [aria-expanded=true] svg { transform:rotate(180deg); }
.history { flex-wrap:wrap; gap:8px 24px; margin:0 24px 16px; padding:14px; border-radius:8px; background:var(--soft); color:var(--muted); font-size:13px; overflow-wrap:anywhere; }
fieldset { margin:0; padding:0; border:0; min-width:0; }
.venue-form label { font-weight:600; gap:7px; margin:0 0 16px; }
.venue-form :is(input,select,textarea) { padding:10px; min-height:42px; font-weight:400; }
.venue-form textarea { resize:vertical; }
.timing { display:flex; background:var(--soft); padding:4px; border-radius:9px; margin-bottom:18px; }
.timing button { flex:1; height:36px; border-radius:6px; color:var(--muted); }
.timing [aria-pressed=true] { background:var(--panel); box-shadow:0 1px 4px #192b3d1a; color:var(--accent); font-weight:600; }
.dates { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:12px; }
.dates.instant { grid-template-columns:1fr; }
.dates label { margin:0; }
fieldset>small { display:block; margin:6px 0 16px; }
fieldset>label:last-child { margin:0; }
@container(max-width:880px) {
  .plan-grid { padding-inline:16px; gap:10px; grid-template-columns:minmax(0,1fr) 156px 78px 66px 140px; }
  .place img { display:none; }
}
@container(max-width:690px) {
  .titles { display:none; }
  .plan-grid { grid-template-columns:minmax(0,1fr) auto; gap:12px 6px; padding:16px 16px 10px; }
  .place { grid-column:1; }
  .state { grid-area:1/2; align-self:start; justify-self:end; }
  .period { grid-column:1/-1; display:flex; flex-wrap:wrap; gap:4px 10px; }
  .affected { font-size:13px; }
  .affected span { display:inline; font-weight:400; color:var(--muted); }
  .affected.none { visibility:hidden; }
  .operations { gap:16px; }
  .history { margin-inline:16px; }
}
@media(max-width:550px) {
  .dates { grid-template-columns:1fr; }
  .tools .primary { padding-inline:12px; }
}
</style>
