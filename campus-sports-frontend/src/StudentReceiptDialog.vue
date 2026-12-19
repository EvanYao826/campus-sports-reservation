<script setup lang="ts">
import { ref } from 'vue'
import { ElDialog } from 'element-plus'
import { CheckCircle2, CircleAlert, Clock3 } from 'lucide-vue-next'
import { type Order, hour, refundLabels, yuan } from './api'

defineProps<{order:Order; loading:boolean}>()
const emit = defineEmits<{close:[]; refresh:[]}>()
const visible = ref(true)
</script>

<template>
  <ElDialog v-model="visible" :title="order.refundNo?'退款详情':'取消详情'" width="450px" class="dialog"
            align-center @closed="emit('close')">
    <div v-if="order.refundNo" class="record-result" :class="order.refundStatus==='SUCCESS'?'success':'warning'">
      <CheckCircle2 v-if="order.refundStatus==='SUCCESS'" :size="21"/><Clock3 v-else :size="21"/>
      {{refundLabels[order.refundStatus!]}}<strong>{{yuan(order.refundAmount!)}}</strong>
    </div>
    <div v-else class="record-result">
      <CircleAlert :size="20"/>已取消 · {{order.paymentStatus==='SUCCESS'?'已支付，不退款':order.paymentNo?'未扣款':'免费预约'}}
    </div>
    <dl class="record-fields">
      <dt>场地</dt><dd><strong>{{order.name}}</strong></dd>
      <dt>预约时段</dt><dd>{{order.start.slice(0,10)}}　{{hour(order.start)}} – {{hour(order.endTime)}}</dd>
      <dt>取消原因</dt><dd>{{order.cancelReason || '未记录'}}</dd>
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
    <template v-if="order.refundNo && !order.refundedAt">
      <small>场地已释放，退款待管理员处理。</small>
      <button class="outline wide" :disabled="loading" @click="emit('refresh')">刷新进度</button>
    </template>
  </ElDialog>
</template>
