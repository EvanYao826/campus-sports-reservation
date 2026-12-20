<script setup lang="ts">
import { type Activity, schedule, stamp, reviewLabels } from './activity'
defineProps<{ item: Activity }>()
</script>
<template>
  <div class="activity-info">
    <dl>
      <dt>运动项目</dt><dd>{{item.sport}}</dd>
      <dt>举办单位</dt><dd>{{item.organizer}}</dd>
      <dt>负责人</dt><dd>{{item.leader}}</dd>
      <dt>活动时间</dt><dd>{{schedule(item)}} <span>（北京时间）</span></dd>
      <dt>活动地点</dt><dd>{{item.location}}</dd>
      <dt>报名人数</dt><dd>{{item.count}} / {{item.capacity}} 人</dd>
      <template v-if="item.applicantName">
        <dt>申报人</dt><dd>{{item.applicantName}}</dd>
      </template>
      <template v-if="item.applicantName || item.mine">
        <dt>申报时间</dt><dd>{{stamp(item.createdAt)}}</dd>
        <dt>审核状态</dt><dd>{{reviewLabels[item.status]}}　{{item.reviewedAt ? stamp(item.reviewedAt) : ''}}</dd>
      </template>
    </dl>
    <p v-if="item.changeReason" class="reason">{{item.status==='CANCELLED'?'活动已取消':'安排已调整'}}　{{item.changeReason}}</p>
    <p v-if="item.reviewReason" class="reason">驳回原因　{{item.reviewReason}}</p>
    <h3>活动介绍</h3>
    <p>{{item.description}}</p>
  </div>
</template>
