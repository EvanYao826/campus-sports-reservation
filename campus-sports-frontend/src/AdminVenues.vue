<script setup lang="ts">
import VenueCheckinSettings from './VenueCheckinSettings.vue'
import VenueReviews from './VenueReviews.vue'
import { computed, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { Plus, RefreshCw, Layers, Search } from 'lucide-vue-next'
import { ApiError, api, fail, useSession, yuan, type Venue, venueImage } from './api'
import type { Permission } from './admin'
import { images, type Settings, type Category, type Details } from './venueSettings'
import VenueCalendar from './VenueCalendar.vue'
import VenuePrices from './VenuePrices.vue'
import VenuePhotoPicker from './VenuePhotoPicker.vue'

const props = defineProps<{venues:Venue[]; permissions:Permission[]; busy:boolean}>()
const emit = defineEmits<{refresh:[]}>()
const can = (code:Permission) => props.permissions.includes(code)
const manage = computed(()=>can('VENUE_MANAGE'))
const session=useSession()
const batch=ref(false)
const uncalibrated=computed(()=>props.venues.filter(v=>v.checkinRevision===0))
const keyword = ref('')
const visible = computed(()=>props.venues.filter(v=>(v.name+v.location+v.sport).includes(keyword.value.trim())))
const titles = {categories:'分类管理', details:'场地资料', schedule:'开放日历', prices:'价格规则', policy:'预约规则'}
type Mode = keyof typeof titles
const mode = ref<Mode>('details')
const dialog = ref(false), working = ref(false)
const current = ref<Venue>(), settings = ref<Settings>(), details = ref<Details>()
const latest=ref<Settings>()
function reconcile(useLatest:boolean) {
  const section=mode.value
  if (!settings.value || !latest.value || section==='categories') return
  if (section==='details' && details.value) {
    const base=settings.value.details, draft=details.value
    const merged={...latest.value.details}
    if (useLatest) photo.value=null
    else {
      // 只把本页编辑过的字段带到新版本上，避免修改简介时还原已更新的地址。
      for (const key of Object.keys(base) as (keyof Details)[]) {
        if(key!=='revision' && draft[key]!==base[key]) Object.assign(merged,{[key]:draft[key]})
      }
    }
    settings.value=latest.value
    details.value=merged
  } else if (useLatest) settings.value=latest.value
  else settings.value[section].revision=latest.value[section].revision
  latest.value=undefined
}
const categories = ref<Category[]>([])
const blankCategory = () => ({id:0, name:'', image:'badminton'})
const category = ref(blankCategory())
const categoryImage = computed(()=>categories.value.find(c=>c.id===details.value?.categoryId)?.image)
const photo = ref<Blob|null>(null)
const cropping = ref(false)
const base = '/admin/venues'
const fields = [
  ['advanceDays','最多提前天数',0,30,1], ['paymentMinutes','支付期限（分钟）',1,120,1],
  ['minMinutes','最短时长（分钟）',30,720,30], ['maxMinutes','最长连续时长（分钟）',30,720,30],
  ['cancelMinutes','提前取消（分钟）',0,10080,1]
] as const

async function run(action:()=>Promise<void>) {
  if (working.value || props.busy) return
  working.value = true
  try { await action() } catch(e) { fail(e) } finally { working.value = false }
}
async function fetchCategories() {
  categories.value = await api<Category[]>('/admin/categories')
  category.value = blankCategory()
}
function open(section:Mode, venue?:Venue) {
  run(async()=>{
    photo.value = null
    cropping.value = false
    latest.value=undefined
    mode.value = section
    current.value = venue
    if (section==='categories' || section==='details') await fetchCategories()
    settings.value = venue ? await api<Settings>(base+'/'+venue.id+'/settings') : undefined
    details.value = settings.value ? {...settings.value.details} : {
      revision:0, name:'', categoryId:categories.value[0]?.id ?? 0, location:'', description:'', image:null, indoor:true
    }
    dialog.value = true
  })
}
function save() {
  if (cropping.value || latest.value) return
  run(async()=>{
    const id = current.value?.id
    const section = mode.value
    if (section==='categories') {
      const c = category.value
      await api('/admin/categories'+(c.id?'/'+c.id:''), {name:c.name, image:c.image}, c.id?'PUT':'POST')
      await fetchCategories()
      ElMessage.success('分类已保存')
    } else {
      if (section==='details') {
        let body: Details | FormData = details.value!
        if (photo.value) {
          const form = new FormData()
          form.append('details', new Blob([JSON.stringify(body)], {type:'application/json'}))
          form.append('photo', photo.value, 'venue.jpg')
          body = form
        }
        try {
          const result=await api<{id:number}>(base+(id?'/'+id:''), body, id?'PUT':'POST')
          if (!id) area.value={id:result.id,name:details.value!.name}
        } catch(e) {
          if (id && e instanceof ApiError && e.status===409) latest.value=await api<Settings>(base+'/'+id+'/settings')
          throw e
        }
      } else if (settings.value && id) {
        try {
          await api(base+'/'+id+'/'+section, settings.value[section], 'PUT')
        } catch(e) {
          if (e instanceof ApiError && e.status===409) latest.value=await api<Settings>(base+'/'+id+'/settings')
          throw e
        }
      }
      dialog.value = false
      if (!id) keyword.value=''
      ElMessage.success(id?'已保存'+titles[section]:'场地已创建，请先配置签到范围')
    }
    emit('refresh')
  })
}
function remove(c:Category) {
  if (!confirm('确定删除分类「'+c.name+'」？')) return
  run(async()=>{
    await api('/admin/categories/'+c.id, undefined, 'DELETE')
    await fetchCategories()
    ElMessage.success('分类已删除')
  })
}
function toggle(v:Venue) {
  const open = v.status!=='OPEN'
  if (open && !v.checkinRadius) {
    if (can('VENUE_CHECKIN')) area.value=v
    else ElMessage.warning('请联系有权限的管理员设置签到范围')
    return
  }
  if (!confirm(open?'确认开放「'+v.name+'」？请先核对开放日历、价格和预约规则。':'暂停此场地的新预约？已有预约将保留。')) return
  run(async()=>{
    await api(base+'/'+v.id+'/opening',{open},'PUT')
    emit('refresh')
  })
}
const reviews=ref<Venue>(), area=ref<Pick<Venue,'id'|'name'>>()
</script>

<template>
  <section class="admin-content venue-admin">
    <div class="heading">
      <h1>场地管理</h1>
      <div class="tools">
        <button v-if="manage && session.demoCheckin && uncalibrated.length" class="outline" @click="batch=true">批量设置签到范围</button>
        <button v-if="manage" class="outline" @click="open('categories')"><Layers :size="16"/>分类管理</button>
        <button class="outline" :disabled="busy || working" @click="emit('refresh')"><RefreshCw :size="16"/>刷新</button>
        <button v-if="manage" class="primary" @click="open('details')"><Plus :size="16"/>新增场地</button>
      </div>
    </div>
    <div class="lookup">
      <label class="search"><Search :size="16"/><input v-model="keyword" type="search" aria-label="搜索场地" placeholder="场地名称、分类或位置"></label>
      <small>共 {{visible.length}} 块场地</small>
    </div>
    <div class="admin-list">
      <div v-if="!visible.length" class="empty">{{busy?'加载中…':keyword?'没有匹配的场地':'暂无可管理的场地'}}</div>
      <article class="row court" v-for="v in visible" :key="v.id">
        <img :src="venueImage(v.image)" alt="">
        <div class="details">
          <h3>{{v.name}}<span class="tag" :class="{closed:v.status!=='OPEN'}">{{v.status==='OPEN'?'开放中':'暂停预约'}}</span></h3>
          <p>{{v.sport}} · {{v.indoor?'室内':'室外'}} · {{v.location}}</p>
          <p class="checkin-meta">
            <span :class="{incomplete:!v.checkinRevision}">{{!v.checkinRadius?'签到范围未设置':(v.checkinRevision?'定位签到':'示例坐标，待校准')+' · '+v.checkinRadius+' 米'}}</span>
            <RouterLink v-if="can('USER_MANAGE') && v.hasCheckinStaff===false" to="/admin/staff">未配签到人员，去分配</RouterLink>
          </p>
          <div class="links">
            <button @click="reviews=v">场地评价{{v.reviews?' · '+v.reviews.average.toFixed(1)+' 星':''}}</button>
            <button v-if="manage" @click="open('details',v)">编辑资料</button>
            <button v-if="can('VENUE_SCHEDULE')" @click="open('schedule',v)">开放日历</button>
            <button v-if="can('VENUE_PRICE')" @click="open('prices',v)">价格规则</button>
            <button v-if="manage" @click="open('policy',v)">预约规则</button>
            <button v-if="can('VENUE_CHECKIN')" @click="area=v">签到范围</button>
          </div>
        </div>
        <div class="column"><small>今日开放</small>{{v.hours.join('、') || '今日休息'}}</div>
        <div class="column"><small>今日价格</small>{{v.hours.length?yuan(v.price):"今日休息"}}{{v.hours.length && v.price?' / 小时起':''}}</div>
        <button class="outline" v-if="can('VENUE_OPEN')" @click="toggle(v)" :disabled="busy || working">{{v.status==='OPEN'?'暂停预约':'恢复预约'}}</button>
      </article>
    </div>

    <VenueCheckinSettings v-if="area" :venue="area" @saved="emit('refresh')" @close="area=undefined"/>
    <VenueCheckinSettings v-if="batch" :batch="uncalibrated" @saved="emit('refresh')" @close="batch=false"/>
    <VenueReviews v-if="reviews" :venue="reviews" managed @close="reviews=undefined"/>
    <ElDialog v-model="dialog" class="dialog" :title="mode==='details'&&!current?'新增场地':titles[mode]" width="660px"
      align-center destroy-on-close :close-on-click-modal="false" :show-close="!working" :close-on-press-escape="!working">
      <form class="venue-form" @submit.prevent="save">
        <p v-if="current">{{current.name}} · 保存后对新预约生效，已有订单保留原有规则。</p>
        <template v-if="mode==='categories'">
          <div class="category-item" v-for="c in categories" :key="c.id">
            <img :src="venueImage(c.image)" alt="">
            <strong>{{c.name}}</strong><small>{{c.venueCount}} 块</small>
            <button type="button" @click="category={...c}">编辑</button>
            <button type="button" :disabled="!!c.venueCount" @click="remove(c)">删除</button>
          </div>
          <h4>{{category.id?'编辑分类':'新增分类'}}</h4>
          <div class="pair">
            <label>分类名称<input required maxlength="64" v-model.trim="category.name"></label>
            <label>默认配图<select v-model="category.image"><option v-for="(title,key) in images" :key="key" :value="key">{{title}}</option></select></label>
          </div>
          <small>使用中的分类不能删除。更换配图将同步更新继承该配图的场地。</small>
        </template>
        <template v-else-if="mode==='details' && details">
          <p v-if="!current">新场地默认暂停预约，每天 08:00–22:00 开放，默认免费。保存后可设置日历和价格。</p>
          <label>场地名称<input required maxlength="128" v-model.trim="details.name" placeholder="例如 综合馆羽毛球场 2 号"></label>
          <div class="pair">
            <label>运动分类<select required v-model="details.categoryId"><option v-for="c in categories" :key="c.id" :value="c.id">{{c.name}}</option></select></label>
            <label>场地环境<select v-model="details.indoor"><option :value="true">室内</option><option :value="false">室外</option></select></label>
          </div>
          <small v-if="current">地址修改仅影响新单，旧单保留原址。实际迁址请新建场地，或等有效订单结束后暂停预约、同步调整地址与签到范围。</small>
          <label>场地位置<input required maxlength="255" v-model.trim="details.location"></label>
          <label>场地简介<textarea maxlength="1000" rows="3" v-model="details.description" placeholder="设施、装备及使用注意事项"></textarea></label>
          <VenuePhotoPicker :key="details.revision" v-model="details.image" v-model:photo="photo" v-model:cropping="cropping"
            :category-image="categoryImage" :disabled="working" />
        </template>
        <VenueCalendar v-else-if="mode==='schedule' && settings" :schedule="settings.schedule"/>
        <VenuePrices v-else-if="mode==='prices' && settings" :prices="settings.prices"/>
        <template v-else-if="mode==='policy' && settings">
          <div class="pair">
            <label v-for="[key,label,min,max,step] in fields" :key="key">{{label}}
              <input type="number" required :min="min" :max="max" :step="step" v-model.number="settings.policy[key]">
              <small>{{min}}–{{max}}{{step>1?'，每档 30 分钟':''}}</small>
            </label>
          </div>
          <p>提前 0 天表示仅限当天。同一学生在本场地的相邻预约合并计算连续时长。支付最迟到开场，未付订单可随时取消。</p>
        </template>
        <section role="alert" v-if="latest && mode!=='categories'">
          <h4>其他人已修改{{titles[mode]}}，上方草稿已保留。请核对最新配置</h4>
          <fieldset class="current-config" disabled>
            <template v-if="mode==='details'">
              <p>{{latest.details.name}} · {{latest.details.location}}</p>
              <p>{{categories.find(c=>c.id===latest?.details.categoryId)?.name}} · {{latest.details.indoor?'室内':'室外'}}</p>
              <p>{{latest.details.description || '暂无简介'}}</p>
              <img v-if="latest.details.image" width="140" :src="venueImage(latest.details.image)" alt="最新配图">
              <p v-else>使用分类配图</p>
            </template>
            <VenueCalendar v-else-if="mode==='schedule'" :schedule="latest.schedule"/>
            <VenuePrices v-else-if="mode==='prices'" :prices="latest.prices"/>
            <template v-else><p v-for="[key,label] in fields" :key="key">{{label}}　{{latest.policy[key]}}</p></template>
          </fieldset>
          <p v-if="mode==='details'">继续编辑会保留你改过的字段，其余字段采用最新值。请核对合并后的地址和配图再保存。</p>
          <p v-else>继续编辑后，保存会替换这一组配置，请把需要保留的改动合并到草稿。</p>
          <button type="button" class="outline" @click="reconcile(true)">放弃草稿，载入最新值</button>
          <button type="button" class="outline" @click="reconcile(false)">已核对，继续编辑草稿</button>
        </section>
        <div class="form-end">
          <button class="outline" type="button" :disabled="working" @click="mode==='categories' && category.id ? category=blankCategory() : dialog=false">取消</button>
          <button class="primary" :disabled="working || busy || cropping || !!latest">{{mode==='categories'?(category.id?'保存分类':'新增分类'):'保存'}}</button>
        </div>
      </form>
    </ElDialog>
  </section>
</template>

<style scoped>
.current-config { max-height:260px; overflow:auto; min-width:0; border:1px solid var(--line); border-radius:8px; margin:12px 0; }
.heading, .tools, .lookup, .links, .category-item { display:flex; align-items:center; gap:10px; flex-wrap:wrap; }
.lookup { margin-bottom:16px; }
.lookup .search { width:min(280px,100%); }
.checkin-meta { flex-wrap:wrap; margin-top:4px; font-size:13px; }
.checkin-meta .incomplete { color:#92500c; }
.checkin-meta a { color:var(--accent); }
.links { gap:6px 16px; margin-top:8px; font-size:13px; color:var(--accent); }
.links button:hover, .category-item button:hover { text-decoration:underline; }
.court .column { max-width:19%; overflow-wrap:anywhere; }
.court .details { overflow-wrap:anywhere; min-width:0; }
.category-item { padding:8px 0; border-bottom:1px solid var(--line); }
.category-item img { width:54px; height:38px; }
.category-item strong { flex:1; }
.category-item button { color:var(--accent); }
.venue-form img { border-radius:6px; object-fit:cover; }
@media(max-width:740px) {
  .heading h1 { width:100%; }
  .tools { gap:6px; }
  .tools button { font-size:13px; padding-inline:10px; }
  .court .column { max-width:none; }
  .court .links { gap:6px 12px; }
}
@media(max-width:370px) { .tools svg { display:none; } }
</style>
