#!/usr/bin/env python3
"""Подготовка словарей xiboard.

Читает исходники частотных списков и полных словарей, пишет:
  assets/ru_words.txt, assets/en_words.txt, assets/el_words.txt
  assets/known_ru.bin, assets/known_en.bin  (фильтры Блума)

Исходники скачиваются отдельно (см. assets/README-words.txt):
  FrequencyWords 2018: ru/en/el _full.txt
  danakt/russian-words: russian.txt, russian_surnames.txt (windows-1251)
  dwyl/english-words: words_alpha.txt

Запуск:
  python3 tools/prepare-words.py /путь/к/исходникам
"""

import os
import sys

RU = "абвгдежзийклмнопрстуфхцчшщъыьэюя"
EN = "abcdefghijklmnopqrstuvwxyz"
EL = ("αβγδεζηθικλμνξοπρστυφχψω"
      "άέήίόύώϊϋΐΰς")

RU_LIMIT = 160_000
EN_LIMIT = 100_000
EL_LIMIT = 50_000
BLOOM_BITS_PER_WORD = 13
BLOOM_HASHES = 4

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(HERE, "assets")


def greek_key(word):
    accents = "άέήίόύώϊϋΐΰ"
    plain = "αεηιουωιυιυ"
    out = []
    for ch in word.lower():
        if ch == "ς":
            ch = "σ"
        k = accents.find(ch)
        if k >= 0:
            ch = plain[k]
        out.append(ch)
    return "".join(out)


def read_frequency(path, alphabet, limit, key):
    seen = {}
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            parts = line.split()
            if len(parts) != 2:
                continue
            word = parts[0].strip().lower()
            if not word or len(word) > 40:
                continue
            if any(ch not in alphabet for ch in word):
                continue
            word = word.replace("ё", "е")
            try:
                count = int(parts[1])
            except ValueError:
                continue
            if count <= 0:
                continue
            k = key(word)
            old = seen.get(k)
            if old is None:
                seen[k] = [word, count]
            else:
                old[1] += count
                if count > 0:
                    old[0] = word
    ranked = sorted(seen.values(), key=lambda e: (-e[1], e[0]))
    return ranked[:limit]


def write_frequency(path, rows):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for word, count in rows:
            f.write("%s\t%d\n" % (word, count))


def fnv(data, basis):
    h = basis
    for b in data:
        h ^= b
        h = (h * 0x100000001B3) & 0xFFFFFFFFFFFFFFFF
    return h


def bloom_bytes(words, bits_per_word=BLOOM_BITS_PER_WORD):
    """Тот же фильтр, что читает DictBloom.java."""
    unique = sorted(set(words))
    bit_count = max(64, ((len(unique) * bits_per_word + 7) // 8) * 8)
    data = bytearray(bit_count // 8)
    b1 = 0xCBF29CE484222325
    b2 = 0x9E3779B97F4A7C15
    for word in unique:
        raw = word.encode("utf-8")
        h1 = fnv(raw, b1)
        h2 = fnv(raw, b2)
        for i in range(BLOOM_HASHES):
            x = (h1 + i * h2) & 0x7FFFFFFFFFFFFFFF
            idx = x % bit_count
            data[idx >> 3] |= 1 << (idx & 7)
    return bytes(data), len(unique)


def read_forms(path, encoding, alphabet):
    words = set()
    with open(path, "rb") as f:
        text = f.read().decode(encoding, errors="replace")
    for line in text.splitlines():
        word = line.strip().lower().replace("ё", "е")
        if not word or len(word) > 40:
            continue
        if any(ch not in alphabet for ch in word):
            continue
        words.add(word)
    return words


def main():
    src = sys.argv[1] if len(sys.argv) > 1 else "."
    print("== частотные списки")
    ru = read_frequency(os.path.join(src, "ru_full.txt"), RU, RU_LIMIT,
                        lambda w: w)
    en = read_frequency(os.path.join(src, "en_full.txt"), EN, EN_LIMIT,
                        lambda w: w)
    el = read_frequency(os.path.join(src, "el_full.txt"), EL, EL_LIMIT,
                        greek_key)
    write_frequency(os.path.join(ASSETS, "ru_words.txt"), ru)
    write_frequency(os.path.join(ASSETS, "en_words.txt"), en)
    write_frequency(os.path.join(ASSETS, "el_words.txt"), el)
    print("ru=%d en=%d el=%d" % (len(ru), len(en), len(el)))

    print("== полные словари (защита от автозамены)")
    ru_forms = read_forms(os.path.join(src, "russian.txt"), "cp1251", RU)
    ru_names = read_forms(os.path.join(src, "russian_surnames.txt"),
                          "cp1251", RU)
    en_forms = read_forms(os.path.join(src, "words_alpha.txt"), "utf-8", EN)
    ru_all = ru_forms | ru_names
    data, n = bloom_bytes(ru_all)
    with open(os.path.join(ASSETS, "known_ru.bin"), "wb") as f:
        f.write(data)
    print("known_ru.bin: %d слов, %.2f МБ" % (n, len(data) / 1048576.0))
    data, n = bloom_bytes(en_forms)
    with open(os.path.join(ASSETS, "known_en.bin"), "wb") as f:
        f.write(data)
    print("known_en.bin: %d слов, %.2f МБ" % (n, len(data) / 1048576.0))


if __name__ == "__main__":
    main()
