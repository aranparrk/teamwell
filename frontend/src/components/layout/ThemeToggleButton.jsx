import { Moon, Sun } from "lucide-react";
import { useTheme } from "../../theme/ThemeContext";
import IconButton from "../form/IconButton";

export default function ThemeToggleButton() {
  const { theme, toggleTheme } = useTheme();
  const isDark = theme === "dark";

  return (
    <IconButton
      icon={isDark ? Sun : Moon}
      iconSize="menu"
      label={isDark ? "라이트모드로 전환" : "다크모드로 전환"}
      onClick={toggleTheme}
    />
  );
}
