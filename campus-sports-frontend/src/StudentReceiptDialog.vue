<script setup lang="ts">
import { ref, computed, onUnmounted } from 'vue'
import { ElDialog } from 'element-plus'
import { CheckCircle2, CircleAlert, Clock3 } from 'lucide-vue-next'
import { signIn, checkinError } from './checkin'
import { bookingStatus, bookingLabels, windowLabel } from './bookingStatus'
import { type Order, hour, refundLabels, yuan, useSession } from './api'

const props=defineProps<{order:Order; loading:boolean; fromNotice?:boolean}>()
const session=useSession()
const emit = defineEmits<{close:[]; refresh:[]; signed:[]}>()
const visible=ref(true), locating=ref(false), problem=ref(''), now=ref(Date.now())
const status=computed(()=>bookingStatus(props.order,now.value+session.offset))
const timer=setInterval(()=>{now.value=Date.now()},1000)
onUnmounted(()=>{clearInterval(timer);visible.value=false})
async function checkIn() {
  if(locating.value || props.loading) return
  locating.value=true
  problem.value=''
  try {
    if(await signIn(props.order,()=>visible.value)) {
      visible.value=false
      emit('signed')
    }
  } catch(e) {
    problem.value=checkinError(e)
    emit('refresh')
  } finally {locating.value=false}
}
</script>

<template>
  <ElDialog v-model="visible" :title="order.refundNo?'退款详情':order.status==='CANCELLED'?'取消详情':'订单详情'" width="450px" class="dialog"
            align-center @closed="emit('close')">
    <div v-if="order.status!=='CANCELLED'" class="record-result" :class="{warning:order.status==='NO_SHOW'}">
      {{bookingLabels[status]}}<strong>{{yuan(order.amount!)}}</strong>
    </div>
    <div v-else-if="order.refundNo" class="record-result" :class="order.refundStatus==='SUCCESS'?'success':'warning'">
      <CheckCircle2 v-if="order.refundStatus==='SUCCESS'" :size="21"/><Clock3 v-else :size="21"/>
      {{refundLabels[order.refundStatus!]}}<strong>{{yuan(order.refundAmount!)}}</strong>
    </div>
    <div v-else class="record-result">
      <CircleAlert :size="20"/>已取消 · {{order.paymentStatus==='SUCCESS'?'已支付，不退款':order.paymentNo?'未扣款':'免费预约'}}
    </div>
    <dl class="record-fields">
      <dt>场地</dt><dd><strong>{{order.name}}</strong></dd>
      <dt>预约时段</dt><dd>{{order.start.slice(0,10)}}　{{hour(order.start)}} – {{hour(order.endTime)}}</dd>
      <template v-if="order.status==='CANCELLED'"><dt>取消原因</dt><dd>{{order.cancelReason || '未记录'}}</dd></template>
      <template v-else>
        <dt>地点</dt><dd>{{order.location}}</dd>
        <template v-if="order.checkinTime"><dt>{{order.checkinMethod==='LOCATION'?'定位签到':'人工登记'}}</dt><dd>{{order.checkinTime.replace('T',' ')}}</dd></template>
        <template v-if="order.status==='NO_SHOW'"><dt>核实结果</dt><dd>未到场。如有异议，请联系场馆人员。</dd></template>
        <template v-if="order.status==='ARCHIVED'"><dt>历史订单</dt><dd>签到功能启用前的预约，不计入履约统计。</dd></template>
        <template v-if="order.status==='CONFIRMED' && !order.checkinTime">
          <template v-if="status==='VERIFY'">
            <dt>到场记录</dt><dd>场次已结束，场馆正在核实漏签，无需再次签到。</dd>
          </template>
          <template v-else-if="status==='CHECKIN_LATE'">
            <dt>到场签到</dt><dd>自助签到已截止，场次结束前可联系工作人员补签。</dd>
          </template>
          <template v-else>
            <dt>到场签到</dt><dd>{{windowLabel(order)}} · {{order.checkinRadius?'场地 '+order.checkinRadius+' 米内定位一次':'请找现场工作人员补签'}}</dd>
            <dt>取消规则</dt><dd>{{order.cancelMinutes?'至少提前 '+order.cancelMinutes+' 分钟取消':'开场前可取消'}}，签到后不可取消</dd>
          </template>
        </template>
        <template v-if="order.rating"><dt>我的评价</dt><dd>{{order.rating}} 星　{{order.reviewContent}}</dd></template>
      </template>
      <template v-if="order.refundedAt"><dt>模拟到账</dt><dd>{{order.refundedAt.replace('T',' ')}}</dd></template>
    </dl>
    <details class="record-fold">
      <summary>{{order.paymentNo?'订单与流水号':'预约信息'}}</summary>
      <dl class="record-fields">
        <dt>预约号</dt><dd class="serial">{{order.reservationNo}}</dd>
        <template v-if="order.refundNo || order.paymentStatus==='SUCCESS'"><dt>原收款</dt><dd>{{yuan(order.amount!)}}</dd></template>
        <template v-if="order.paymentNo"><dt>支付单号</dt><dd class="serial">{{order.paymentNo}}</dd></template>
        <template v-if="order.refundNo"><dt>退款单号</dt><dd class="serial">{{order.refundNo}}</dd></template>
      </dl>
    </details>
    <template v-if="fromNotice && status==='CHECKIN_DUE' && order.checkinRadius">
      <p v-if="problem" role="alert">{{problem}}。也可请工作人员补签。</p>
      <div class="record-footer">
        <button class="primary" :disabled="loading || locating" @click="checkIn">{{locating?'定位中…':problem?'重试签到':'立即签到'}}</button>
      </div>
    </template>
    <template v-if="order.refundNo && !order.refundedAt">
      <small>场地已释放，退款待管理员处理。</small>
      <button class="outline wide" :disabled="loading" @click="emit('refresh')">刷新进度</button>
    </template>
  </ElDialog>
</template>
