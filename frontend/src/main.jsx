import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router";
import "./index.css";
import AuthProvider from "./auth/AuthProvider.jsx";
import TermReconsentPrompt from "./pages/auth/terms/TermReconsentPrompt.jsx";
import AppRoutes from "./routes/AppRoutes.jsx";
import ThemeProvider from "./theme/ThemeProvider.jsx";

createRoot(document.getElementById("root")).render(
  <StrictMode>
    <ThemeProvider>
      <BrowserRouter>
        <AuthProvider>
          <AppRoutes />
          <TermReconsentPrompt />
        </AuthProvider>
      </BrowserRouter>
    </ThemeProvider>
  </StrictMode>,
);
