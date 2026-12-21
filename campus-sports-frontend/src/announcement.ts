export const categories = ['校园通知', '场地维护', '开放调整', '赛事活动']
export interface Announcement {
  id:number
  category:string
  title:string
  content?:string
  cover?:string
  pinned:boolean
  status:'DRAFT'|'PUBLISHED'|'WITHDRAWN'
  publishTime?:string
  expiresAt?:string
  revision:number
}
export const stamp=(s?:string)=>s?.slice(0,16).replace('T',' ') || ''
