import sys

import torch
from transformers import (
    AutoModelForCausalLM,
    AutoTokenizer,
    LogitsProcessor,
    LogitsProcessorList,
)


class ProfessorLogitsProcessor(LogitsProcessor):
    OPENING = " Так, посмотрим, что тут у нас."

    VERDICTS = [
        " Вердикт: неудовлетворительно.",
        " Код работает на вашей машине. На моей — нет.",
        " Тестов нет. README нет. Совести тоже.",
        " Это не лабораторная, это заявление о намерениях.",
        " Я бы поставил пять. Но совесть не позволяет.",
        " Ваша работа войдёт в историю. Как пример антипаттерна.",
        " Git это запомнит. Я — тоже.",
        " Трансформеры бы справились. Но им неловко.",
        " Увы, это не решение.",
        " Дальше можно не читать.",
    ]

    CONNECTIVES = [
        " Однако это не отменяет того, что",
        " Увы, но",
        " С точки зрения UNIX,",
        " Браво, но",
        " В мире NLP,",
        " Коллега, признаюсь:",
        " По канонам software engineering,",
        " Смело, но",
        " На уровне токенов,",
        " С точки зрения тестов,",
    ]

    BOOST = [
        "grep", "pipe", "POSIX", "git", "token", "agent",
        "test", "review", "bug", "fix", "API", "CI",
        "SOLID", "DRY", "KISS", "код", "тест", "работа", "однако",
    ]
    SUPPRESS = [
        "конечно", "важно", "следует", "необходимо", "является",
        "данный", "таким", "образом", "спасибо", "пожалуйста",
        "готов", "рад",
    ]

    def __init__(self, tokenizer, every=18, max_new_tokens=240):
        self.tokenizer = tokenizer
        self.every = every
        self.max_new_tokens = max_new_tokens
        self.boost_ids = self._ids(self.BOOST)
        self.suppress_ids = self._ids(self.SUPPRESS)
        self.reset()

    def _ids(self, words):
        ids = set()
        for word in words:
            for variant in (" " + word, word):
                encoded = self.tokenizer.encode(variant, add_special_tokens=False)
                if len(encoded) == 1:
                    ids.add(encoded[0])
        return sorted(ids)

    def reset(self):
        self.queue = []
        self.last_len = None
        self.prompt_len = None
        self.gap = self.every
        self.injection = 0
        self.forced = []

    def _boundary(self, last_id):
        text = self.tokenizer.decode([last_id])
        return bool(text) and text[-1] in ".!?…\n"

    def _inside_code(self, row):
        return self.tokenizer.decode(row[-200:]).count("```") % 2 == 1

    def _force(self, scores, text):
        tokens = self.tokenizer.encode(text, add_special_tokens=False)
        self.queue = tokens[1:]
        scores[0, tokens[0]] = scores.max() + 100.0
        self.forced.append(text.strip())

    def __call__(self, input_ids, scores):
        if self.last_len is None or input_ids.shape[1] <= self.last_len:
            self.reset()
            self.prompt_len = input_ids.shape[1]
        self.last_len = input_ids.shape[1]

        scores[:, self.boost_ids] += 1.3
        scores[:, self.suppress_ids] -= 4.0

        if self.queue:
            token = self.queue.pop(0)
            scores[0, token] = scores.max() + 100.0
            return scores

        step = input_ids.shape[1] - self.prompt_len
        if step == 0:
            self._force(scores, self.OPENING)
            self.gap = 0
            return scores

        if step > self.max_new_tokens - 25:
            return scores

        self.gap += 1
        if self.gap < self.every:
            return scores
        if not self._boundary(int(input_ids[0, -1])):
            return scores
        if self._inside_code(input_ids[0]):
            return scores

        number = self.injection
        self.injection += 1
        if number % 2 == 0:
            text = self.VERDICTS[(number // 2) % len(self.VERDICTS)]
        else:
            text = self.CONNECTIVES[(number // 2) % len(self.CONNECTIVES)]

        self._force(scores, text)
        self.gap = 0
        return scores

MODEL_NAME = "Qwen/Qwen2.5-7B-Instruct"
CPU_MODEL_NAME = "Qwen/Qwen2.5-1.5B-Instruct"
MAX_NEW_TOKENS = 240
SEED = 7

DEFAULT_PROMPT = (
    "Напиши рецензию на лабораторную работу студента по NLP. "
    "Студент реализовал LogitsProcessor, который добавляет бонус словам "
    "«нейросеть» и «трансформер» и штрафует слово «костыль». "
    "Внутри — магические числа, тестов нет, README тоже нет. "
    "Зато код работает на моей машине."
)


def generate(model, tokenizer, prompt, device, processor=None):
    torch.manual_seed(SEED)

    encoded = tokenizer.apply_chat_template(
        [{"role": "user", "content": prompt}],
        add_generation_prompt=True,
        return_tensors="pt",
    )

    # Универсальная распаковка: работает и с Tensor, и с BatchEncoding
    if hasattr(encoded, "input_ids"):
        input_ids = encoded.input_ids.to(device)
        attention_mask = getattr(encoded, "attention_mask", None)
        if attention_mask is not None:
            attention_mask = attention_mask.to(device)
        else:
            attention_mask = torch.ones_like(input_ids)
    else:
        input_ids = encoded.to(device)
        attention_mask = torch.ones_like(input_ids)

    kwargs = dict(
        max_new_tokens=MAX_NEW_TOKENS,
        do_sample=True,
        temperature=0.65,
        top_p=0.9,
        repetition_penalty=1.05,
        pad_token_id=tokenizer.eos_token_id,
        attention_mask=attention_mask,
    )
    if processor is not None:
        processor.reset()
        kwargs["logits_processor"] = LogitsProcessorList([processor])

    with torch.inference_mode():
        output = model.generate(input_ids=input_ids, **kwargs)

    return tokenizer.decode(
        output[0, input_ids.shape[1]:], skip_special_tokens=True
    ).strip()


def main():
    prompt = sys.argv[1] if len(sys.argv) > 1 else DEFAULT_PROMPT

    device = (
        "mps" if torch.backends.mps.is_available()
        else "cuda" if torch.cuda.is_available()
        else "cpu"
    )
    model_name = CPU_MODEL_NAME if device == "cpu" else MODEL_NAME
    dtype = torch.float32 if device == "cpu" else torch.float16

    print(f"Устройство: {device}; модель: {model_name}")
    tokenizer = AutoTokenizer.from_pretrained(model_name)
    model = AutoModelForCausalLM.from_pretrained(model_name, dtype=dtype).to(device)
    model.eval()
    if tokenizer.pad_token_id is None:
        tokenizer.pad_token_id = tokenizer.eos_token_id

    print(f"\nПромпт:\n{prompt}\n")

    print("=" * 70)
    print("1. БЕЗ ПРОЦЕССОРА")
    print("=" * 70)
    baseline = generate(model, tokenizer, prompt, device)
    print(baseline)

    print("\n" + "=" * 70)
    print("2. С ПРОЦЕССОРОМ")
    print("=" * 70)
    processor = ProfessorLogitsProcessor(
        tokenizer, max_new_tokens=MAX_NEW_TOKENS
    )
    processed = generate(model, tokenizer, prompt, device, processor=processor)
    print(processed)

    print("\n" + "=" * 70)
    print("ПРОВЕРКА")
    print("=" * 70)
    print("Вставки процессора:")
    for number, phrase in enumerate(processor.forced, 1):
        print(f"  {number}. {phrase}")

    found = sum(phrase in processed for phrase in processor.forced)
    print(f"\nНайдено в обработанном тексте: {found}/{len(processor.forced)}")
    print(f"Те же вставки в тексте без процессора: "
          f"{sum(phrase in baseline for phrase in processor.forced)}"
          f"/{len(processor.forced)}")


if __name__ == "__main__":
    main()
