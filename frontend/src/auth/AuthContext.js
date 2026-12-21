import { createContext, useContext } from "react";

export const AuthContext = createContext(null);

/**
 * 로그인 상태를 읽는다. AuthProvider 안에서만 쓸 수 있다(FE-15).
 * @returns {{
 *   status: "loading" | "authenticated" | "anonymous",
 *   account: { accountId: number, role: string, companyId?: number, employeeId?: number } | null,
 *   signIn: (loginData: object) => void,
 *   signOut: () => Promise<void>,
 * }}
 */
export function useAuth() {
  const context = useContext(AuthContext);

  if (!context) {
    throw new Error("useAuth는 AuthProvider 안에서 사용해야 합니다.");
  }

  return context;
}
