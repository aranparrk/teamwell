class ContentError(Exception):
    """콘텐츠 하나를 처리하지 못한 이유. 메시지에는 주소나 토큰을 넣지 않는다."""

    def __init__(self, reason: str) -> None:
        super().__init__(reason)
        self.reason = reason
