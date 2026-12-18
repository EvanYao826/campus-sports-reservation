export type Role = 'ADMIN' | 'VENUE_MANAGER' | 'STUDENT'
export type Permission = 'VENUE_VIEW' | 'ORDER_VIEW' | 'VENUE_OPEN' | 'VENUE_MANAGE' | 'VENUE_PRICE' | 'VENUE_SCHEDULE' | 'FINANCE_VIEW'
  | 'USER_MANAGE' | 'ROLE_MANAGE' | 'ACTIVITY_REVIEW' | 'BOOKING' | 'ACTIVITY_JOIN'

export interface Overview {
  permissions: Permission[]
  venueCount: number | null
  openVenues: number | null
  orderCount: number | null
  todayConfirmed: number | null
  pendingPayments: number | null
  students: number | null
  staff: number | null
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
