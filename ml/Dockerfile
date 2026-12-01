FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY votesaathi_ml ./votesaathi_ml
COPY models ./models
EXPOSE 8001
HEALTHCHECK --interval=30s --timeout=5s CMD python -c "import urllib.request;urllib.request.urlopen('http://localhost:8001/health')"
CMD ["uvicorn", "votesaathi_ml.api:app", "--host", "0.0.0.0", "--port", "8001"]
