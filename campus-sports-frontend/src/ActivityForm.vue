<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Send } from 'lucide-vue-next'
import { api, fail, useSession } from './api'
import { type Activity, type Proposal, sports } from './activity'

const router = useRouter(), route = useRoute()
const session = useSession()
const form = reactive<Proposal>({title:'',sport:'',organizer:'',
  location:'',startTime:'',endTime:'',capacity:30,description:''})
const busy = ref(false), reason = ref('')
onMounted(async ()=>{
  if (!route.query.from) return
  busy.value=true
  try {
    const id = Number(route.query.from)
    if (!Number.isSafeInteger(id)) throw Error('申报记录无效')
    const source = await api<Activity>('/activities/'+id)
    if (!source.mine || source.status!=='REJECTED') throw Error('仅可重新提交本人被驳回的活动')
    reason.value=source.reviewReason || ''
    const { title, sport, organizer, location, startTime, endTime, capacity, description } = source
    Object.assign(form, { title, sport, organizer, location, capacity, description,
      startTime: startTime.slice(0,16), endTime: endTime.slice(0,16) })
  } catch(e) {
    fail(e)
    await router.replace('/activities?scope=mine')
  } finally { busy.value=false }
})
async function submit() {
  if (busy.value) return
  if (form.endTime<=form.startTime) return ElMessage.warning('结束时间须晚于开始时间')
  busy.value=true
  try {
    await api('/activities',form)
    ElMessage.success('已提交，等待管理员审核')
    await router.replace('/activities?scope=mine')
  } catch(e) { fail(e) } finally { busy.value=false }
}
</script>
<template>
  <section class="proposal">
    <RouterLink class="back" to="/activities"><ArrowLeft :size="16"/>返回活动中心</RouterLink>
    <div class="heading"><h1>{{reason?'重新申报':'申报活动'}}</h1></div>
    <form class="light-form" @submit.prevent="submit">
      <p v-if="reason" class="reason">上次驳回原因　{{reason}}</p>
      <p>审核通过后，活动负责人显示你的用户名。仅审核管理员可见真实姓名。请事先确认活动地点，申报不会自动预约场地。</p>
      <label>活动名称<input v-model.trim="form.title" maxlength="80" required placeholder="例如，学院三人篮球交流赛"></label>
      <label>运动项目<select v-model="form.sport" required><option disabled value="">选择运动项目</option><option v-for="s in sports" :key="s">{{s}}</option></select></label>
      <label>举办单位<input v-model.trim="form.organizer" maxlength="80" required placeholder="学院、社团或组织名称"></label>
      <label>负责人（用户名）<input :value="session.user?.username" readonly></label>
      <label>开始时间（北京时间）<input v-model="form.startTime" type="datetime-local" required></label>
      <label>结束时间（北京时间）<input v-model="form.endTime" type="datetime-local" required></label>
      <label>活动地点<input v-model.trim="form.location" maxlength="120" required placeholder="详细地址或集合地点"></label>
      <label>报名人数上限<input v-model.number="form.capacity" type="number" required min="1" max="1000"></label>
      <label class="intro">活动介绍<textarea v-model.trim="form.description" rows="4" maxlength="2000" required placeholder="介绍活动安排、参加条件和注意事项，请勿填写个人隐私信息"></textarea></label>
      <footer><small>全部为必填项</small><button type="submit" class="primary" :disabled="busy"><Send :size="16"/>提交审核</button></footer>
    </form>
  </section>
</template>
