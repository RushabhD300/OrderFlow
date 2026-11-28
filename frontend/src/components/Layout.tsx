import { NavLink, Outlet, useNavigate } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { useCart } from '../lib/useCart'

const linkClass = ({ isActive }: { isActive: boolean }) =>
  `rounded-md px-3 py-2 text-sm font-medium ${isActive ? 'bg-stone-100 text-stone-900' : 'text-stone-600 hover:text-stone-900'}`

export function Layout() {
  const { user, logout } = useAuth()
  const { itemCount } = useCart()
  const navigate = useNavigate()

  const handleLogout = async () => {
    await logout().catch(() => undefined)
    navigate('/')
  }

  return (
    <div className="min-h-screen">
      <header className="border-b border-stone-200 bg-white">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-2 px-4 py-3">
          <NavLink to="/" className="mr-4 text-lg font-semibold tracking-tight">
            Order<span className="text-indigo-600">Flow</span>
          </NavLink>
          <nav className="flex flex-1 flex-wrap items-center gap-1">
            <NavLink to="/" end className={linkClass}>
              Shop
            </NavLink>
            {user?.role === 'CUSTOMER' && (
              <NavLink to="/orders" className={linkClass}>
                My orders
              </NavLink>
            )}
            {user?.role === 'ADMIN' && (
              <>
                <NavLink to="/admin/products" className={linkClass}>
                  Products
                </NavLink>
                <NavLink to="/admin/orders" className={linkClass}>
                  Orders
                </NavLink>
              </>
            )}
          </nav>
          <div className="flex items-center gap-2 text-sm">
            {user ? (
              <>
                {user.role === 'CUSTOMER' && (
                  <NavLink to="/cart" className={linkClass}>
                    Cart{itemCount > 0 && <span className="ml-1 rounded-full bg-indigo-600 px-2 py-0.5 text-xs text-white">{itemCount}</span>}
                  </NavLink>
                )}
                <span className="hidden text-stone-500 sm:inline">{user.username}</span>
                <button onClick={handleLogout} className="rounded-md px-3 py-2 font-medium text-stone-600 hover:text-stone-900">
                  Log out
                </button>
              </>
            ) : (
              <>
                <NavLink to="/login" className={linkClass}>
                  Log in
                </NavLink>
                <NavLink to="/register" className="rounded-md bg-indigo-600 px-3 py-2 font-medium text-white hover:bg-indigo-700">
                  Sign up
                </NavLink>
              </>
            )}
          </div>
        </div>
      </header>
      <main className="mx-auto max-w-6xl px-4 py-8">
        <Outlet />
      </main>
    </div>
  )
}
