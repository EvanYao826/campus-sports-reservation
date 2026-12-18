<script setup lang="ts">
import { computed, onBeforeUnmount, ref, shallowRef, watch, watchEffect } from 'vue'
import { ElDialog, ElMessage } from 'element-plus'
import { Crop, ImagePlus, RotateCw, RotateCcw, ZoomIn, ZoomOut } from 'lucide-vue-next'
import { venueImage } from './api'
import { images } from './venueSettings'

const image = defineModel<string|null>({required:true})
const photo = defineModel<Blob|null>('photo',{required:true})
const cropping = defineModel<boolean>('cropping',{required:true})
const props = defineProps<{categoryImage?:string; disabled:boolean}>()
const fileInput = ref<HTMLInputElement>()
const previewUrl = ref('')
const savedImage = image.value
const preview = computed(()=>{
  const key = image.value || props.categoryImage
  return previewUrl.value || (key && venueImage(key))
})
watch(photo, (blob,_,cleanup)=>{
  const url = blob ? URL.createObjectURL(blob) : ''
  previewUrl.value = url
  if (url) cleanup(()=>URL.revokeObjectURL(url))
}, {immediate:true})

const width = 960, height = 540
const canvas = ref<HTMLCanvasElement>()
const source = shallowRef<HTMLImageElement>()
const original = shallowRef<HTMLImageElement>()
const editing = ref(false), processing = ref(false)
const zoom = ref(1), turns = ref(0), x = ref(0), y = ref(0)
let lastCrop = {turns:0,zoom:1,x:0,y:0}
let disposed = false
onBeforeUnmount(()=>{ disposed=true })

function restore() {
  photo.value = null
  original.value = undefined
  image.value = savedImage
}
function usePreset(event:Event) {
  const value = (event.target as HTMLSelectElement).value
  if (value==='custom') return
  photo.value=null
  original.value=undefined
  image.value=value || null
}

async function choose(event:Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || cropping.value || props.disabled) return
  if (file.size>5*1024*1024) return ElMessage.error('图片不能超过 5 MB，请压缩后再选择')
  cropping.value=true
  const url = URL.createObjectURL(file)
  try {
    const bytes = new Uint8Array(await file.slice(0,12).arrayBuffer())
    const header = String.fromCharCode(...bytes)
    const supported = (file.type==='image/jpeg' && header.startsWith('\xff\xd8\xff'))
      || (file.type==='image/png' && header.startsWith('\x89PNG\r\n\x1a\n'))
      || (file.type==='image/webp' && header.startsWith('RIFF') && header.slice(8)==='WEBP')
    if (!supported) throw Error('请选择 JPG、PNG 或 WebP 图片')
    const img = new Image()
    img.src=url
    await img.decode()
    if (img.naturalWidth*img.naturalHeight>32000000) throw Error('图片分辨率过高，请选择 3200 万像素以内的图片')
    if (!disposed) start(img)
  } catch(e) {
    if (!disposed) {
      cropping.value=false
      ElMessage.error(e instanceof DOMException ? '无法读取图片，请重新选择' : (e as Error).message)
    }
  } finally { URL.revokeObjectURL(url) }
}

function start(img:HTMLImageElement) {
  source.value=img
  if (img===original.value) {
    turns.value=lastCrop.turns
    zoom.value=lastCrop.zoom
    move(lastCrop.x,lastCrop.y)
  } else reset()
  editing.value=true
  cropping.value=true
}
function reset(rotation=0) {
  turns.value=rotation
  zoom.value=1
  x.value=y.value=0
}
function close() {
  source.value=undefined
  cropping.value=false
}
const size = computed(()=>{
  const img=source.value
  if (!img) return {scale:1, dx:0, dy:0}
  const w=turns.value%2 ? img.naturalHeight : img.naturalWidth
  const h=turns.value%2 ? img.naturalWidth : img.naturalHeight
  const scale=Math.max(width/w,height/h)*zoom.value
  return {scale,dx:Math.max(0,(w*scale-width)/2),dy:Math.max(0,(h*scale-height)/2)}
})
function move(left:number,top:number) {
  const {dx,dy}=size.value
  x.value=Math.min(dx,Math.max(-dx,left))
  y.value=Math.min(dy,Math.max(-dy,top))
}
watch(zoom,(value,old)=>move(x.value*value/old,y.value*value/old),{flush:'sync'})
watchEffect(()=>{
  const img=source.value, ctx=canvas.value?.getContext('2d')
  if (!img || !ctx) return
  ctx.save()
  ctx.fillStyle='#fff'
  ctx.fillRect(0,0,width,height)
  ctx.translate(width/2+x.value,height/2+y.value)
  ctx.rotate(turns.value*Math.PI/2)
  ctx.scale(size.value.scale,size.value.scale)
  ctx.drawImage(img,-img.naturalWidth/2,-img.naturalHeight/2)
  ctx.restore()
})

let drag:{id:number; left:number; top:number} | undefined
function pointerDown(e:PointerEvent) {
  if (!e.isPrimary || e.button!==0 || processing.value) return
  canvas.value!.setPointerCapture(e.pointerId)
  drag={id:e.pointerId,left:e.clientX,top:e.clientY}
}
function pointerMove(e:PointerEvent) {
  if (drag?.id!==e.pointerId || !canvas.value?.hasPointerCapture(e.pointerId)) return
  const ratio=width/canvas.value.getBoundingClientRect().width
  move(x.value+(e.clientX-drag.left)*ratio,y.value+(e.clientY-drag.top)*ratio)
  drag.left=e.clientX
  drag.top=e.clientY
}
function confirmCrop() {
  if (!canvas.value || processing.value) return
  processing.value=true
  canvas.value.toBlob(blob=>{
    processing.value=false
    if (disposed) return
    if (!blob || blob.size>1024*1024) return ElMessage.error('裁剪结果无法保存，请重新选择图片')
    lastCrop={turns:turns.value,zoom:zoom.value,x:x.value,y:y.value}
    photo.value=blob
    original.value=source.value
    image.value=null
    editing.value=false
  },'image/jpeg',0.9)
}
</script>

<template>
  <div class="photo-picker">
    <div class="caption">场地配图</div>
    <div class="selection">
      <img v-if="preview" class="preview" :src="preview" alt="配图预览">
      <div class="controls">
        <div class="buttons">
          <input ref="fileInput" hidden type="file" accept="image/jpeg,image/png,image/webp" @change="choose" aria-label="本地图片">
          <button type="button" class="outline" :disabled="disabled || cropping" @click="fileInput?.click()">
            <ImagePlus :size="16"/>{{photo || image?.startsWith('upload-')?'更换图片':'本地上传'}}
          </button>
          <button v-if="original" type="button" class="link" :disabled="disabled" @click="start(original)"><Crop :size="15"/>重新裁剪</button>
          <button v-if="photo" type="button" class="link" :disabled="disabled" @click="restore">撤销上传</button>
        </div>
        <small>JPG、PNG 或 WebP，最大 5 MB，最多 3200 万像素</small>
        <select aria-label="场地配图" :disabled="disabled" :value="photo?'custom':image || ''" @change="usePreset">
          <option v-if="photo" value="custom">已裁剪 · 保存场地后生效</option>
          <option v-if="savedImage?.startsWith('upload-')" :value="savedImage">已保存的本地图片</option>
          <option value="">跟随分类</option>
          <option v-for="(name,key) in images" :key="key" :value="key">{{name}}</option>
        </select>
      </div>
    </div>
    <ElDialog v-model="editing" append-to-body destroy-on-close align-center width="620px" class="dialog crop-dialog"
      title="裁剪场地图片" :close-on-click-modal="false" :show-close="!processing" :close-on-press-escape="!processing" @closed="close">
      <p>拖动图片调整位置，使用滑块缩放。保存尺寸为 960 × 540 像素。</p>
      <div class="frame" :inert="processing">
        <canvas ref="canvas" :width="width" :height="height" tabindex="0" aria-label="裁剪区域，使用方向键移动图片"
          @pointerdown="pointerDown" @pointermove="pointerMove" @lostpointercapture="drag=undefined"
          @keydown.left.prevent="move(x-12,y)" @keydown.right.prevent="move(x+12,y)"
          @keydown.up.prevent="move(x,y-12)" @keydown.down.prevent="move(x,y+12)"></canvas>
      </div>
      <div class="zoom" :inert="processing">
        <ZoomOut :size="17"/><input type="range" aria-label="缩放" v-model.number="zoom" min="1" max="4" step="0.01">
        <ZoomIn :size="17"/><output>{{Math.round(zoom*100)}}%</output>
      </div>
      <div class="bottom-tools">
        <button type="button" :disabled="processing" @click="reset((turns+1)%4)"><RotateCw :size="16"/>旋转</button>
        <button type="button" :disabled="processing" @click="reset()"><RotateCcw :size="16"/>重置</button>
        <div class="buttons">
          <button type="button" class="outline" :disabled="processing" @click="editing=false">取消</button>
          <button type="button" class="primary" :disabled="processing" @click="confirmCrop">确认裁剪</button>
        </div>
      </div>
    </ElDialog>
  </div>
</template>

<style scoped>
.caption { margin:10px 0 5px; }
.selection { display:grid; grid-template-columns:35% minmax(0,1fr); align-items:center; gap:16px; }
.preview { display:block; width:100%; aspect-ratio:16/9; object-fit:cover; background:var(--soft); border-radius:8px; }
.controls { display:grid; gap:6px; min-width:0; }
.controls select { padding-block:5px; }
.buttons,.zoom,.bottom-tools { display:flex; align-items:center; gap:10px; }
.buttons,.bottom-tools { flex-wrap:wrap; }
.buttons .outline { padding:0 13px; }
.link { color:var(--accent); font-size:13px; }
.frame { position:relative; }
.frame::after { content:''; position:absolute; inset:0; pointer-events:none; background:
  linear-gradient(to right,transparent calc(100% - 1px),#ffffff8a 0) 0 0/33.333% 100%,
  linear-gradient(to bottom,transparent calc(100% - 1px),#ffffff8a 0) 0 0/100% 33.333%; }
canvas { width:100%; display:block; cursor:grab; touch-action:none; }
canvas:active { cursor:grabbing; }
.zoom { margin:18px 0; }
.zoom input { flex:1; min-width:0; accent-color:var(--action); }
output { min-width:45px; text-align:right; }
.bottom-tools { gap:16px; }
.bottom-tools .buttons { margin-left:auto; }
@media (max-width:540px) {
  .selection { grid-template-columns:1fr; gap:10px; }
  .preview { width:min(100%,210px); }
  .bottom-tools { gap:12px; }
  .bottom-tools .buttons { flex-basis:100%; justify-content:flex-end; }
}
</style>
