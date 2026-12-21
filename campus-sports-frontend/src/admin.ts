export type Role = 'ADMIN' | 'VENUE_MANAGER' | 'STUDENT'
export type Permission = 'VENUE_VIEW' | 'ORDER_VIEW' | 'ORDER_CHECKIN' | 'VENUE_OPEN' | 'VENUE_MANAGE' | 'VENUE_CHECKIN' | 'VENUE_PRICE' | 'VENUE_SCHEDULE' | 'VENUE_MAINTAIN' | 'FINANCE_VIEW'
  | 'USER_MANAGE' | 'ROLE_MANAGE' | 'ACTIVITY_REVIEW' | 'BOOKING' | 'ACTIVITY_JOIN'

export interface ReportFilter {
  days?:number
  from?:string
  to?:string
  venueId?:string
}

export interface DashboardReport {
  venueId?:number
  states:{status:string; total:number}[]
  fromDate: string
  toDate: string
  bookings: {day:string; startHour:number; total:number}[]
  courts: {id:number; name:string; sport:string; image:string; total:number}[]
  latest: {reservationNo:string; name:string; image:string; username:string; startTime:string; endTime:string; status:string; attendance?:string; amount?:number}[]
  finance?: {receipts:number; refunds:number; net:number}
  newStudents?: number
}

export interface Overview {
  updatedAt: string
  report: DashboardReport | null
  permissions: Permission[]
  venueCount: number | null
  openVenues: number | null
  orderCount: number | null
  todayTotal: number | null
  checkinDue: number | null
  inUse: number | null
  todayConfirmed: number | null
  pendingPayments: number | null
  students: number | null
  staff: number | null
  pendingVerification: number | null
  overdueRefunds: number | null
  failedRefunds: number | null
  pendingActivities: number | null
}

export interface AdminUser {
  id: string
  username: string
  role: Role
  status: 'ACTIVE' | 'DISABLED'
  studentNo: string | null
  college: string | null
  grade: string | null
  createdAt: string
  venueCount: number
}

export interface AccessOptions {
  roles: {code: Role; name: string; permissions: Permission[]}[]
  permissions: {code: Permission; name: string; type: string}[]
  venues: {id: number; name: string}[]
}
