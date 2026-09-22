import { createRouter, createWebHashHistory, RouteRecordRaw } from 'vue-router'
import AppLayout from '@/layouts/AppLayout.vue'
import WorkspaceView from '@/views/WorkspaceView.vue'
import ChatView from '@/views/ChatView.vue'
import GroupChatView from '@/views/GroupChatView.vue'
import GroupsView from '@/views/GroupsView.vue'
import LoginView from '@/views/LoginView.vue'
import RegisterView from '@/views/RegisterView.vue'
import ProfileView from '@/views/ProfileView.vue'
import FriendsView from '@/views/FriendsView.vue'
import NotFoundView from '@/views/NotFoundView.vue'
import { useAuthStore } from '@/stores/auth'

const routes: Array<RouteRecordRaw> = [
  {
    path: '/',
    redirect: '/workspace'
  },
  {
    path: '/workspace',
    component: AppLayout,
    children: [
      {
        path: '',
        name: 'workspace',
        component: WorkspaceView,
        meta: { requiresAuth: true }
      },
      {
        path: 'chat/:friendId',
        name: 'chat',
        component: ChatView,
        meta: { requiresAuth: true }
      },
      {
        path: 'group/:groupId',
        name: 'group-chat',
        component: GroupChatView,
        meta: { requiresAuth: true }
      }
    ]
  },
  {
    path: '/groups',
    component: AppLayout,
    children: [
      {
        path: '',
        name: 'groups',
        component: GroupsView,
        meta: { requiresAuth: true }
      }
    ]
  },
  {
    path: '/profile',
    component: AppLayout,
    children: [
      {
        path: '',
        name: 'profile',
        component: ProfileView,
        meta: { requiresAuth: true }
      }
    ]
  },
  {
    path: '/friends',
    component: AppLayout,
    children: [
      {
        path: '',
        name: 'friends',
        component: FriendsView,
        meta: { requiresAuth: true }
      }
    ]
  },
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { requiresAuth: false, guestOnly: true }
  },
  {
    path: '/register',
    name: 'register',
    component: RegisterView,
    meta: { requiresAuth: false, guestOnly: true }
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: NotFoundView,
    meta: { requiresAuth: false }
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach((to) => {
  const authStore = useAuthStore()

  if (to.meta.requiresAuth && !authStore.isAuthenticated) {
    return {
      name: 'login',
      query: { redirect: to.fullPath }
    }
  }

  if (to.meta.guestOnly && authStore.isAuthenticated) {
    return { name: 'workspace' }
  }

  return true
})

export default router
