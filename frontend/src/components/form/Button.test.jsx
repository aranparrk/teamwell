import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import Button from "./Button";

describe("Button", () => {
  it("글자를 보여 주고 누르면 onClick을 부른다", async () => {
    const handleClick = vi.fn();
    render(<Button onClick={handleClick}>저장</Button>);

    await userEvent.click(screen.getByRole("button", { name: "저장" }));

    expect(handleClick).toHaveBeenCalledTimes(1);
  });

  it("loading이면 버튼을 막고 눌러도 onClick을 부르지 않는다", async () => {
    const handleClick = vi.fn();
    render(
      <Button loading onClick={handleClick}>
        저장
      </Button>,
    );

    const button = screen.getByRole("button");
    await userEvent.click(button);

    expect(button).toBeDisabled();
    expect(button).toHaveAttribute("aria-busy", "true");
    expect(handleClick).not.toHaveBeenCalled();
  });

  it("type을 주지 않으면 form을 제출하지 않는 button 형식이다", () => {
    render(<Button>취소</Button>);

    expect(screen.getByRole("button", { name: "취소" })).toHaveAttribute(
      "type",
      "button",
    );
  });
});
