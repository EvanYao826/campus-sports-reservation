<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Mail, Smartphone } from 'lucide-vue-next'
import { api, fail, useSession } from './api'

const contact = defineModel<string>('contact',{required:true})
const code = defineModel<string>('code',{required:true})
defineProps<{busy:boolean}>()
const session=useSession()
const mobile=ref(true), sending=ref(false), destination=ref<HTMLInputElement>()
const now=ref(Date.now()), last=ref(''), until=ref(0), demoCode=ref('')
const countdown=computed(()=>contact.value===last.value ? Math.max(0,Math.ceil((until.value-now.value)/1000)) : 0)
const timer=setInterval(()=>now.value=Date.now(),1000)
onUnmounted(()=>clearInterval(timer))
watch(contact,()=>code.value='')

function switchTo(phone:boolean){
  if(mobile.value===phone) return
  mobile.value=phone
  contact.value=''
}
async function send(){
  if(!destination.value?.reportValidity() || sending.value || countdown.value) return
  sending.value=true
  const address=contact.value
  try {
    const receipt=await api<{demoCode:string|null; retryAfter:number}>('/auth/code',{contact:address})
    last.value=address
    demoCode.value=receipt.demoCode || ''
    now.value=Date.now()
    until.value=now.value+receipt.retryAfter*1000
    if(!session.demoCodes) ElMessage.success('验证码已发送，5 分钟内有效')
  }catch(e){fail(e)}finally{sending.value=false}
}
</script>
<template>
  <div class="contact-tabs" role="group" aria-label="验证方式">
    <button type="button" :aria-pressed="mobile" :disabled="busy || sending" @click="switchTo(true)"><Smartphone :size="16"/>手机号</button>
    <button type="button" :aria-pressed="!mobile" :disabled="busy || sending" @click="switchTo(false)"><Mail :size="16"/>邮箱</button>
  </div>
  <label>{{mobile?'手机号':'邮箱地址'}}
    <input ref="destination" v-model.trim="contact" :type="mobile?'tel':'email'" :autocomplete="mobile?'tel':'email'"
      :maxlength="mobile?11:254" :pattern="mobile?'1[3-9][0-9]{9}':undefined" :placeholder="mobile?'请输入 11 位手机号':'请输入邮箱地址'"
      :readonly="busy || sending" required>
  </label>
  <label for="signup-code">验证码</label>
  <div class="code-row">
    <input id="signup-code" v-model.trim="code" inputmode="numeric" autocomplete="one-time-code" required
      pattern="[0-9]{6}" maxlength="6" placeholder="6 位验证码">
    <button type="button" class="outline" :disabled="busy || sending || !!countdown" @click="send">
      {{sending?'发送中…':countdown?countdown+' 秒后重发':'获取验证码'}}
    </button>
  </div>
  <small v-if="session.demoCodes" class="demo-code" aria-live="polite">
    本地演示，不实际发送短信或邮件。
    <template v-if="last===contact && demoCode">模拟验证码 <strong>{{demoCode}}</strong>，5 分钟内有效。</template>
  </small>
</template>
