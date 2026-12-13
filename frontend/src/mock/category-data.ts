import type { StoredCategory } from './db'

/** 与 docs/schema.sql 初始化的 13 项内置分类完全一致 */
export const CATEGORY_SEED: StoredCategory[] = [
  { id: 1, userId: null, isSystem: 1, name: '餐饮美食', type: 1, icon: 'Utensils', color: '#FF6B6B', sortOrder: 1 },
  { id: 2, userId: null, isSystem: 1, name: '零食饮料', type: 1, icon: 'Coffee', color: '#FFA94D', sortOrder: 2 },
  { id: 3, userId: null, isSystem: 1, name: '交通出行', type: 1, icon: 'Bus', color: '#4DABF7', sortOrder: 3 },
  { id: 4, userId: null, isSystem: 1, name: '学习资料', type: 1, icon: 'BookOpen', color: '#5C7CFA', sortOrder: 4 },
  { id: 5, userId: null, isSystem: 1, name: '生活日用', type: 1, icon: 'ShoppingBag', color: '#20C997', sortOrder: 5 },
  { id: 6, userId: null, isSystem: 1, name: '休闲娱乐', type: 1, icon: 'Gamepad2', color: '#9775FA', sortOrder: 6 },
  { id: 7, userId: null, isSystem: 1, name: '服饰美妆', type: 1, icon: 'Shirt', color: '#F06595', sortOrder: 7 },
  { id: 8, userId: null, isSystem: 1, name: '医疗健康', type: 1, icon: 'HeartPulse', color: '#FF8787', sortOrder: 8 },
  { id: 9, userId: null, isSystem: 1, name: '人情社交', type: 1, icon: 'Users', color: '#FCC419', sortOrder: 9 },
  { id: 10, userId: null, isSystem: 1, name: '其他支出', type: 1, icon: 'MoreHorizontal', color: '#868E96', sortOrder: 10 },
  { id: 11, userId: null, isSystem: 1, name: '生活费', type: 2, icon: 'Wallet', color: '#2B8A3E', sortOrder: 1 },
  { id: 12, userId: null, isSystem: 1, name: '兼职奖学金', type: 2, icon: 'Award', color: '#0CA678', sortOrder: 2 },
  { id: 13, userId: null, isSystem: 1, name: '其他收入', type: 2, icon: 'PlusCircle', color: '#37B24D', sortOrder: 3 },
]
