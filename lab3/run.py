import warnings

warnings.filterwarnings("ignore")
import torch
from transformers import AutoModelForMaskedLM, AutoTokenizer

model_name = "DeepPavlov/rubert-base-cased"
tokenizer = AutoTokenizer.from_pretrained(model_name)
model = AutoModelForMaskedLM.from_pretrained(model_name)

model.eval()

target_words = {"практически", "проекта"}
sentence = "На данном этапе реализация [MASK] завершена."

print(f"Исходное предложение: {sentence}")
print(f"Искомые слова: {target_words}\n")

inputs = tokenizer(sentence, return_tensors="pt")

mask_token_index = torch.where(inputs["input_ids"] == tokenizer.mask_token_id)[1]

with torch.no_grad():
    outputs = model(**inputs)
    logits = outputs.logits

mask_token_logits = logits[0, mask_token_index, :]

probs = torch.nn.functional.softmax(mask_token_logits, dim=-1)

top_10 = torch.topk(probs, 10, dim=1)
top_10_indices = top_10.indices[0].tolist()
top_10_probs = top_10.values[0].tolist()

print("ТОП-10 предсказанных слов на месте [MASK]:")
print("-" * 45)

found_words = set()
for rank, (token_id, prob) in enumerate(
    zip(top_10_indices, top_10_probs), start=1
):
    word = tokenizer.decode([token_id]).strip()

    marker = " <--- НАЙДЕНО!" if word in target_words else ""
    if word in target_words:
        found_words.add(word)

    print(f"{rank:2d}. {word:<15} (вероятность: {prob:.4f}){marker}")

print("-" * 45)
if found_words == target_words:
    print("УСПЕХ! Оба целевых слова вошли в первую десятку.")
else:
    print(f"Найдены не все слова. Найдено: {found_words}")