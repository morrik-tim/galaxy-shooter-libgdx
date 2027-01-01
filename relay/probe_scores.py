"""Проверка рейтинга в отдельной временной SQLite-базе, без VPS."""
import os
import tempfile
import uuid
import relay

with tempfile.TemporaryDirectory(prefix="galaxy-score-check-") as folder:
    previous=os.environ.get("STATE_DIRECTORY")
    os.environ["STATE_DIRECTORY"]=folder
    try:
        old,new,run=[uuid.uuid4().hex for _ in range(3)]
        put=f"put\tlab\tNORMAL\t2\t{old}\t{run}\t123\t10\tPilot"
        assert relay.scores(put)["ack"]==run
        assert relay.scores(put)["ack"]==run
        rows=relay.scores(f"top\tlab\tNORMAL\t2\t{new}\t{old}")["rows"]
        assert len(rows)==1 and rows[0]["mine"] and rows[0]["score"]==123
        assert not relay.scores(f"top\tstable\tNORMAL\t2\t{new}")["rows"]
        assert not relay.scores(f"top\tlab\tNORMAL\t1\t{new}")["rows"]
        print("Rating duplicate delivery, legacy ownership, channel and team isolation passed")
    finally:
        if previous is None: os.environ.pop("STATE_DIRECTORY",None)
        else: os.environ["STATE_DIRECTORY"]=previous
