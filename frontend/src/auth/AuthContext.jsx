import { useCallback, useMemo } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from '../api/client'
import { AuthContext } from './authContextValue'

const ME_KEY = ['auth', 'me']

async function fetchMe() {
  try {
    return await api('/auth/me', { skipUnauthorizedRedirect: true })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) return null
    throw error
  }
}

export function AuthProvider({ children }) {
  const queryClient = useQueryClient()
  const meQuery = useQuery({ queryKey: ME_KEY, queryFn: fetchMe, staleTime: 60_000, retry: false })

  const loginMutation = useMutation({
    mutationFn: ({ email, password }) =>
      api('/auth/login', { method: 'POST', body: { email, password }, skipUnauthorizedRedirect: true }),
    onSuccess: (user) => queryClient.setQueryData(ME_KEY, user),
  })

  const logout = useCallback(async () => {
    try {
      await api('/auth/logout', { method: 'POST', skipUnauthorizedRedirect: true })
    } finally {
      queryClient.clear()
      queryClient.setQueryData(ME_KEY, null)
    }
  }, [queryClient])

  const markLoggedOut = useCallback(() => queryClient.setQueryData(ME_KEY, null), [queryClient])

  const value = useMemo(
    () => ({
      user: meQuery.data ?? null,
      loading: meQuery.isPending,
      login: loginMutation.mutateAsync,
      logout,
      markLoggedOut,
    }),
    [meQuery.data, meQuery.isPending, loginMutation.mutateAsync, logout, markLoggedOut],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
