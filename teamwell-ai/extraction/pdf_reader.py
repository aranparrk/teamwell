"""PDF에서 쪽별 "단어와 위치"를 꺼낸다. 메모리에서만 다루고 디스크에 쓰지 않는다."""

import io
import logging

import pdfplumber
from pdfminer.pdfdocument import PDFEncryptionError
from pdfplumber.utils.exceptions import PdfminerException

from extraction.parser import Word
from extraction.schemas import ErrorCode

MAX_PAGES = 30
MIN_TEXT_LENGTH = 20

# 경고에 PDF 안의 내용이 섞여 로그에 남지 않게 한다.
logging.getLogger("pdfminer").setLevel(logging.ERROR)


class PdfReadError(Exception):
    """PDF를 읽지 못했다. 메시지에는 코드만 담는다."""

    def __init__(self, code: ErrorCode) -> None:
        super().__init__(code)
        self.code: ErrorCode = code


def read_words(pdf: bytes) -> list[list[Word]]:
    """쪽별 단어 목록을 돌려준다.

    PdfReadError: INVALID_PDF(깨짐, 30쪽 초과), ENCRYPTED_PDF, OCR_DISABLED(글자 없음)
    """
    try:
        with pdfplumber.open(io.BytesIO(pdf)) as document:
            if len(document.pages) > MAX_PAGES:
                raise PdfReadError("INVALID_PDF")
            pages = []
            for page in document.pages:
                pages.append(
                    [
                        Word(w["text"], w["x0"], w["x1"], w["top"])
                        for w in page.extract_words()
                    ]
                )
                page.close()
    except PdfReadError:
        raise
    except PdfminerException as error:
        # pdfplumber가 원인을 감싸 던진다. 안에 든 원인으로 나눈다.
        cause = error.args[0] if error.args else None
        encrypted = isinstance(cause, PDFEncryptionError)
        code: ErrorCode = "ENCRYPTED_PDF" if encrypted else "INVALID_PDF"
        raise PdfReadError(code) from None
    except Exception:
        # 깨진 PDF는 pdfminer의 여러 종류 예외를 낸다. 내용이 섞일 수 있어 원인은 버린다.
        raise PdfReadError("INVALID_PDF") from None

    if sum(len(w.text) for words in pages for w in words) < MIN_TEXT_LENGTH:
        raise PdfReadError("OCR_DISABLED")
    return pages
