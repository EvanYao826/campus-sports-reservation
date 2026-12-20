<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { LocateFixed } from 'lucide-vue-next'
import { api, fail, useSession, type Venue } from './api'
import { currentPosition } from './location'

const session=useSession()
type Site=Pick<Venue,'id'|'name'>
type Settings={
  area:{latitude?:number;longitude?:number;radius?:number}
  active:number; open:boolean; revision:number
  history:{revision:number;radius?:number;operator?:string;changedAt:string}[]
}
const props=defineProps<{venue?:Site;batch?:Site[]}>()
const selected=ref<number[]>([])
const settings=ref<Settings>()
const emit=defineEmits<{close:[];saved:[]}>()
const path='/admin/venues/'+props.venue?.id+'/checkin-area'
const visible=ref(true), busy=ref(false), loading=ref(true), configured=ref(false)
const latitude=ref<number>(), longitude=ref<number>(), radius=ref(100)
const locating=ref(false)
const fix=ref<{latitude:number; longitude:number; accuracy:number}>()
const accuracy=computed(()=>{
  const point=fix.value
  if (point && point.latitude===latitude.value && point.longitude===longitude.value) return point.accuracy
})
const uncertain=computed(()=>accuracy.value!==undefined && accuracy.value>radius.value)
onMounted(async()=>{
  try {
    if (props.batch) {
      selected.value=props.batch.slice(0,100).map(v=>v.id)
      return
    }
    settings.value=await api<Settings>(path+'/settings')
    const {area}=settings.value
    if (area.radius) {
      configured.value=true
      latitude.value=area.latitude
      longitude.value=area.longitude
      radius.value=area.radius
    }
  } catch(e) {fail(e);visible.value=false}
  finally {loading.value=false}
})
async function locate() {
  if (busy.value) return
  locating.value=true
  busy.value=true
  try {
    const point=await currentPosition()
    latitude.value=Number(point.latitude.toFixed(6))
    longitude.value=Number(point.longitude.toFixed(6))
    fix.value={latitude:latitude.value,longitude:longitude.value,accuracy:Math.ceil(point.accuracy)}
  } catch(e) {fail(e)}
  finally {busy.value=false;locating.value=false}
}
async function save(disable=false) {
  if (busy.value) return
  if (disable && !confirm('确认关闭此场地的定位签到？再次开放场地前需重新配置。')) return
  if (!disable) {
    const warnings=[]
    if (uncertain.value) warnings.push('定位精度不足，请确认中心坐标准确。')
    if (props.batch) warnings.push('将为所选 '+selected.value.length+' 个演示场地设置相同的中心和半径。')
    else if (settings.value?.active) warnings.push(settings.value.active+' 笔有效预约'+
      (settings.value.revision?'将保留原范围。':'将使用首次校准的范围。'))
    if (warnings.length && !confirm(warnings.join('\n')+'\n确认保存？')) return
  }
  busy.value=true
  try {
    const area={latitude:latitude.value,longitude:longitude.value,radius:radius.value}
    if (props.batch) await api('/admin/venues/checkin-areas',{...area,venueIds:selected.value},'PUT')
    else if (disable) await api(path+'?revision='+settings.value!.revision,undefined,'DELETE')
    else await api(path,{...area,revision:settings.value!.revision},'PUT')
    emit('saved')
    ElMessage.success(disable?'已关闭定位签到':'签到范围已生效')
    visible.value=false
  } catch(e) {fail(e)}
  finally {busy.value=false}
}
</script>
<template>
  <ElDialog v-model="visible" :title="batch?'批量设置签到范围':'签到范围'" class="dialog" width="470px" align-center @closed="emit('close')"
    :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
    <p v-if="loading">正在读取设置…</p>
    <form v-else class="venue-form" @submit.prevent="save()">
      <template v-if="batch">
        <p>仅供演示。只列出未设置或使用示例坐标的场地，已校准的范围不会被覆盖。首次校准会应用到这些场地的已有预约。</p>
        <p v-if="batch.length>100">单次最多 100 个，已选 {{selected.length}} 个。</p>
        <div class="site-list">
          <label v-for="site in batch" :key="site.id"><input type="checkbox" v-model="selected" :value="site.id" :disabled="busy">{{site.name}}</label>
        </div>
      </template>
      <template v-else-if="settings && venue">
        <div class="bar"><strong>{{venue.name}}</strong><span>{{configured?(settings.revision?'已开启':'示例坐标，待校准'):'未开启'}}</span></div>
        <p>在场地中心获取位置，或填写 WGS84 坐标。</p>
        <p v-if="settings.active">{{settings.active}} 笔有效预约{{settings.revision?'保留原签到范围，新订单使用修改后的范围。':'将使用首次校准的范围。'}}</p>
      </template>
      <div class="bar">
        <button type="button" class="outline" :disabled="busy" @click="locate">
          <LocateFixed :size="16"/>{{locating?'定位中…':accuracy?'重新定位':'使用当前位置'}}
        </button>
        <small v-if="accuracy && !uncertain" aria-live="polite">定位精度约 {{accuracy}} 米</small>
      </div>
      <div class="pair">
        <label>纬度<input type="number" v-model.number="latitude" :disabled="busy" required min="-90" max="90" step="any"></label>
        <label>经度<input type="number" v-model.number="longitude" :disabled="busy" required min="-180" max="180" step="any"></label>
      </div>
      <label>签到半径（米）<input type="number" v-model.number="radius" :disabled="busy" required min="20" max="500" step="1"></label>
      <div v-if="uncertain" class="warning" role="status">
        <strong>定位精度约 {{accuracy}} 米，签到半径 {{radius}} 米</strong>
        请核对场地中心后保存。{{session.demoCheckin?'演示环境允许粗略定位，仍需在签到范围内。':'学生使用同样精度的设备将无法定位签到。'}}
      </div>
      <small v-else>可设为 20–500 米。请按场地大小设置。</small>
      <details v-if="settings?.history.length">
        <summary>最近变更</summary>
        <p v-for="h in settings.history" :key="h.revision">{{h.changedAt.replace('T',' ')}} · {{h.operator||'原配置'}} · {{h.radius?h.radius+' 米':'关闭'}}</p>
      </details>
      <small v-if="configured && (settings?.open || settings?.active)" class="block">暂停预约且无有效订单后，才可关闭定位签到。</small>
      <div class="form-end">
        <button type="button" v-if="configured && !settings?.open && !settings?.active" :disabled="busy" @click="save(true)">关闭定位签到</button>
        <button class="primary" :disabled="busy || !!(batch && (!selected.length || selected.length>100))">保存范围</button>
      </div>
    </form>
  </ElDialog>
</template>

<style scoped>
.site-list { max-height:160px; overflow:auto; margin-top:8px; }
.site-list label { display:flex; align-items:center; gap:8px; margin:5px 0; }
.site-list input[type=checkbox] { width:16px; height:16px; }
.block, details { display:block; margin-top:10px; }
summary { cursor:pointer; }
.bar:first-child { margin-top:0; }
.bar span, small, p { color:var(--muted); font-size:13px; line-height:1.65; }
.warning { padding:10px 12px; border-radius:8px; line-height:1.6; font-size:13px; color:#87400d; background:#fff5e5; }
.warning strong { display:block; margin-bottom:2px; }
.form-end .primary { margin-left:auto; }
</style>
