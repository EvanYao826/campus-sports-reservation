<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { Star } from 'lucide-vue-next'
import { api, fail, hour, type Order } from './api'

const props = defineProps<{order:Order}>()
const emit = defineEmits<{close:[]; refresh:[]}>()
const visible = ref(true), busy = ref(false)
const publish = ref(false)
const rating = ref(0), content = ref('')
const score = computed(() => props.order.rating || rating.value)
const labels = ['请选择星级','很差','较差','一般','满意','非常满意']

async function submit() {
  if (!rating.value || props.order.rating || busy.value) return
  busy.value = true
  try {
    await api('/reservations/'+props.order.reservationNo+'/reviews', {rating:rating.value, content:content.value.trim(),visibility:publish.value?'PUBLIC':'VENUE'})
    ElMessage.success('评价已提交')
    visible.value = false
  } catch (e) { fail(e) }
  finally { busy.value = false; emit('refresh') }
}
</script>

<template>
  <ElDialog v-model="visible" :title="order.rating?'我的评价':'评价场地'" class="dialog" width="440px"
    align-center :show-close="!busy" :close-on-click-modal="false" :close-on-press-escape="!busy" @closed="emit('close')">
    <div class="session"><strong>{{order.name}}</strong>
      <small>{{order.start.slice(0,10)}}　{{hour(order.start)}} – {{hour(order.endTime)}}</small>
    </div>
    <form @submit.prevent="submit">
      <div class="stars" role="group" aria-label="场地评分">
        <label v-for="n in 5" :key="n" :class="{lit:n<=score}">
          <input type="radio" name="rating" :aria-label="n+' 星'" :value="n" :checked="n===score" @change="rating=n" :disabled="!!order.rating || busy">
          <Star :size="26" :fill="n<=score?'currentColor':'none'" :stroke-width="1.6"/>
        </label>
        <span aria-live="polite">{{labels[score]}}</span>
      </div>
      <template v-if="order.rating">
        <p class="comment">{{order.reviewContent || '未填写文字评价'}}</p>
        <small>{{order.visibility==='PUBLIC'?'已匿名公开':order.visibility==='VENUE'?'仅本人和场馆可见':'仅本人可见'}}</small>
      </template>
      <template v-else>
        <textarea v-model="content" aria-label="文字评价" maxlength="500" rows="4" :disabled="busy"
          placeholder="分享场地设施、环境或使用感受（选填）"></textarea>
        <small class="counter">{{content.length}} / 500</small>
        <label class="publish"><input type="checkbox" v-model="publish" :disabled="busy">匿名公开评分和文字，供其他同学参考</label>
        <small>{{publish?'请勿填写姓名、学号等个人信息。':'默认仅本人和负责场馆的管理人员可见。'}}</small>
        <div class="record-footer">
          <small>每笔预约仅可评价一次</small>
          <button class="primary" :disabled="!rating || busy">提交评价</button>
        </div>
      </template>
    </form>
  </ElDialog>
</template>

<style scoped>
.session { display:grid; gap:5px; background:var(--soft); border-radius:10px; padding:14px; }
.session strong { font-size:16px; }
.stars { display:flex; align-items:center; margin:14px 0; }
.stars label { position:relative; display:grid; place-items:center; width:40px; height:42px; color:var(--muted); }
.stars input { position:absolute; inset:0; width:100%; height:100%; opacity:0; margin:0; }
.stars input:enabled { cursor:pointer; }
.stars label:focus-within { outline:2px solid var(--action); border-radius:6px; }
.stars .lit { color:#d7820b; }
.stars span { margin-left:10px; font-size:14px; white-space:nowrap; }
textarea { resize:vertical; border:1px solid var(--control-line); border-radius:8px; padding:12px; width:100%; font:inherit; }
.counter { display:block; text-align:right; margin-top:4px; }
.record-footer { align-items:center; justify-content:space-between; margin-top:12px; }
.publish { display:flex; align-items:center; gap:7px; margin:8px 0 3px; }
.publish input { width:17px; height:17px; accent-color:var(--accent); }
.comment { white-space:pre-wrap; overflow-wrap:anywhere; color:var(--text); }
</style>
