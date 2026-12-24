import { createContext, useContext, useState, useEffect, ReactNode } from 'react';
import { api } from '../api/client';
import { AuthResponse, UserInfo } from '../types';

interface AuthContextValue {
  user: UserInfo | null;
  token: string | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<UserInfo>;
  register: (payload: {
    fullName: string;
    email: string;
    password: string;
    studentId: string;
    college?: string;
    department: string;
    phone?: string;
    yearOfStudy?: string;
  }) => Promise<UserInfo>;
  logout: () => void;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem('buzzerx_token'));
  const [user, setUser] = useState<UserInfo | null>(() => {
    const raw = localStorage.getItem('buzzerx_user');
    return raw ? (JSON.parse(raw) as UserInfo) : null;
  });
  const [loading, setLoading] = useState<boolean>(!!token);

  const persist = (auth: AuthResponse) => {
    localStorage.setItem('buzzerx_token', auth.token);
    localStorage.setItem('buzzerx_user', JSON.stringify(auth.user));
    setToken(auth.token);
    setUser(auth.user);
  };

  const refreshUser = async () => {
    if (!localStorage.getItem('buzzerx_token')) {
      setLoading(false);
      return;
    }
    try {
      const { data } = await api.get<UserInfo>('/auth/me');
      localStorage.setItem('buzzerx_user', JSON.stringify(data));
      setUser(data);
    } catch {
      localStorage.removeItem('buzzerx_token');
      localStorage.removeItem('buzzerx_user');
      setToken(null);
      setUser(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    refreshUser();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const login = async (email: string, password: string) => {
    const { data } = await api.post<AuthResponse>('/auth/login', { email, password });
    persist(data);
    return data.user;
  };

  const register = async (payload: {
    fullName: string;
    email: string;
    password: string;
    studentId: string;
    college?: string;
    department: string;
    phone?: string;
    yearOfStudy?: string;
  }) => {
    const { data } = await api.post<AuthResponse>('/auth/register', payload);
    persist(data);
    return data.user;
  };

  const logout = () => {
    localStorage.removeItem('buzzerx_token');
    localStorage.removeItem('buzzerx_user');
    setToken(null);
    setUser(null);
  };

  return (
    <AuthContext.Provider value={{ user, token, loading, login, register, logout, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
