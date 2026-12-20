<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { RefreshCw } from 'lucide-vue-next'
import { api, fail } from './api'
import { type Activity, cover, reviewLabels, schedule, useActivityClock } from './activity'
import ActivityInfo from './ActivityInfo.vue'

const emit = defineEmits<{pendingCount:[count:number]}>()
const items = ref<Activity[]>([]), selected = ref<Activity>()
const dialog = ref(false), busy = ref(false), failed = ref(false)
const filter = ref<Activity['status']>('PENDING')
const visible = computed(()=>items.value.filter(a=>a.status===filter.value))
const rejecting = ref(false), reason = ref('')
const {started} = useActivityClock()
async function load(){
  busy.value=true
  try {
    items.value=await api<Activity[]>('/admin/activities')
    emit('pendingCount',items.value.filter(a=>a.status==='PENDING').length)
    failed.value=false
  } catch(e){ failed.value=true; fail(e) } finally { busy.value=false }
}
onMounted(load)
const action=ref<'CHANGE'|'CANCEL'>()
const plan=ref({location:'',startTime:'',endTime:''})
async function arrange() {
  const item=selected.value
  if(!item || busy.value || !action.value || !reason.value) return
  busy.value=true
  try {
    await api('/admin/activities/'+item.id+'/arrangement',{
      ...plan.value,revision:item.revision,action:action.value,reason:reason.value
    },'PUT')
    ElMessage.success('已通知申报人和已报名学生')
    dialog.value=false
    await load()
  } catch(e) { fail(e) } finally { busy.value=false }
}
function open(a:Activity) {
  action.value=undefined
  plan.value={location:a.location,startTime:a.startTime.slice(0,16),endTime:a.endTime.slice(0,16)}
  selected.value=a
  reason.value=''
  rejecting.value=false
  dialog.value=true
}
async function review(decision:'APPROVED'|'REJECTED'){
  if (!selected.value || busy.value) return
  if (decision==='REJECTED' && !reason.value) return ElMessage.warning('请填写驳回原因')
  busy.value=true
  try {
    await api('/admin/activities/'+selected.value.id+'/review',{decision,reason:reason.value},'PUT')
    ElMessage.success(decision==='APPROVED'?'已通过，活动已发布':'已驳回，申报人可查看原因')
    dialog.value=false
    await load()
  } catch(e){ fail(e) } finally { busy.value=false }
}
</script>
<template>
  <section class="admin-content">
    <div class="heading">
      <h1>活动审核</h1>
      <button class="outline" :disabled="busy" @click="load"><RefreshCw :size="16"/>刷新</button>
    </div>
    <div class="review-filters">
      <button v-for="(label,key) in reviewLabels" :key="key" class="outline" :aria-pressed="filter===key" @click="filter=key">{{label}} {{items.filter(a=>a.status===key).length}}</button>
    </div>
    <div class="admin-list">
      <div v-if="failed || !visible.length" class="empty">{{failed?'加载失败，请刷新重试':busy?'加载中…':'暂无'+reviewLabels[filter]+'活动'}}</div>
      <article v-else v-for="a in visible" :key="a.id" class="row">
        <img :src="cover(a.sport)" alt="">
        <div class="details">
          <h3>{{a.title}}</h3><p>{{a.organizer}} · 申报人 {{a.applicantName}}</p><small>{{schedule(a)}}　{{a.location}}</small>
        </div>
        <button class="outline" :disabled="busy" @click="open(a)">{{a.status==='PENDING'?'审核':'查看详情'}}</button>
      </article>
    </div>
    <ElDialog v-model="dialog" width="560px" :title="selected?.title" class="dialog activity-dialog" align-center>
      <template v-if="selected">
        <ActivityInfo :item="selected"/>
        <template v-if="selected.status==='APPROVED' && !started(selected)">
          <div v-if="!action" class="confirm">
            <button class="outline" @click="action='CANCEL'">取消活动</button>
            <button class="primary" @click="action='CHANGE'">调整时间或地点</button>
          </div>
          <form v-else @submit.prevent="arrange">
            <template v-if="action==='CHANGE'">
              <label>开始时间<input type="datetime-local" v-model="plan.startTime" required></label>
              <label>结束时间<input type="datetime-local" v-model="plan.endTime" required></label>
              <label>地点<input v-model.trim="plan.location" maxlength="120" required></label>
            </template>
            <label>{{action==='CANCEL'?'取消':'变更'}}原因（通知申报人和报名者）<textarea v-model.trim="reason" required maxlength="300"></textarea></label>
            <p>已报名 {{selected.count}} 人，场地预约需另行处理。</p>
            <div class="confirm">
              <button type="button" class="outline" :disabled="busy" @click="action=undefined">返回</button>
              <button class="primary" :disabled="busy || !reason">{{action==='CANCEL'?'确认取消活动':'确认变更'}}</button>
            </div>
          </form>
        </template>
        <template v-if="selected.status==='PENDING'">
          <label v-if="rejecting">驳回原因<textarea rows="3" v-model.trim="reason" required maxlength="300" placeholder="请告知申报人需要修改的内容"></textarea></label>
          <p v-else-if="started(selected)">开始时间已过，请驳回后由学生重新申报。</p>
          <div class="confirm">
            <button class="outline" :disabled="busy" @click="rejecting=!rejecting">{{rejecting?'返回':'驳回'}}</button>
            <button v-if="rejecting" class="primary" :disabled="busy || !reason" @click="review('REJECTED')">确认驳回</button>
            <button v-else class="primary" :disabled="busy || started(selected)" @click="review('APPROVED')">通过并发布</button>
          </div>
        </template>
      </template>
    </ElDialog>
  </section>
</template>
