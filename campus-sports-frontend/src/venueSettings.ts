export interface Category { id: number; name: string; image: string; venueCount: number }
export interface Details {
  revision: number
  categoryId: number; name: string; location: string; description: string; indoor: boolean; image: string | null
}
export interface Schedule {
  revision:number;
  weekly: {weekDay:number; startTime:string; endTime:string}[]
  special: {specialDate:string; startTime:string|null; endTime:string|null}[]
}
export interface Rate {
  dayType: 'ALL'|'WEEKDAY'|'WEEKEND'
  effectiveDate: string; endDate: string|null; startTime: string; endTime: string; unitPrice: number
}
export interface Prices {
  revision:number; pricingType:'PAID'|'FREE'; rates:Rate[] }
export interface Policy {
  revision:number; advanceDays:number; minMinutes:number; maxMinutes:number; paymentMinutes:number; cancelMinutes:number }
export interface Settings { details:Details; schedule:Schedule; prices:Prices; policy:Policy }
export const images: Record<string,string> = {
  badminton:'羽毛球', basketball:'篮球', tennis:'网球', pingpong:'乒乓球', track:'田径场', campus:'校园'
}
export const times = Array.from({length:48}, (_,i)=>String(Math.floor(i/2)).padStart(2,'0')+(i%2?':30':':00'))
export const campusDate = () => new Date(Date.now()+8*3600000).toISOString().slice(0,10)
